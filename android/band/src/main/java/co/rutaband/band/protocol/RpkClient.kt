package co.rutaband.band.protocol

import java.security.MessageDigest

/** One client per connection. UI actions, incoming frames and timers share the session lock. */
class RpkClient(
    private val session: BandSession,
    private val log: (String) -> Unit,
    private val schedule: (Long, () -> Unit) -> Unit,
    private val onApps: (List<BandApp>) -> Unit = {},
) {
    // Only advertise the companion whose message listener is registered on this connection.
    @Volatile var companionId: String? = null
    @Volatile var onMessage: (BandApp, ByteArray) -> Unit = { _, _ -> }
    var onMessageSent: (BandApp, ByteArray) -> Unit = { _, _ -> }
    data class InstallProgress(val percent: Int = 0, val result: String? = null) {
        val active get() = result == null
    }
    var onInstall: (InstallProgress) -> Unit = {}

    private var apps = emptyList<BandApp>()
    private class Action(val id: String, val payload: ByteArray?) // null = delete
    private var lookup: Action? = null
    private class PendingMessage(val app: BandApp, val command: ByteArray, val payload: ByteArray)
    private var launching: PendingMessage? = null
    /** App id that is known to be open on the band, and when LAUNCH was last sent for it. */
    private var openApp: String? = null
    private var lastLaunchMs = 0L
    var clock: () -> Long = System::currentTimeMillis
    val messagePending: Boolean get() = synchronized(session) { lookup != null || launching != null }
    private enum class Stage { PREPARE, UPLOAD, RESULT }
    private class Install(val file: RpkFile, var stage: Stage = Stage.PREPARE)
    private var install: Install? = null
    private class IconUpload(val pkg: String, val data: ByteArray, val finished: (Boolean) -> Unit) {
        val md5: ByteArray = MessageDigest.getInstance("MD5").digest(data)
        var sending = false
    }
    private var icon: IconUpload? = null
    internal val iconPending get() = synchronized(session) { icon != null }
    internal val installPending get() = synchronized(session) { install != null }

    // 22/0 replies do not always include an MD5. Only one owner may use channel 2 at a time.
    internal fun uploadIcon(pkg: String, data: ByteArray, finished: (Boolean) -> Unit) = synchronized(session) {
        checkReady()
        check(install == null && icon == null) { "Kênh tải đang bận" }
        val current = IconUpload(pkg, data, finished)
        icon = current
        try {
            session.sendCommand(RpkProtocol.upload(RpkProtocol.ICON_TYPE, current.md5, data.size),
                what = "22/0 icon $pkg type=50, ${data.size} B") {
                schedule(15_000) {
                    synchronized(session) {
                        if (icon === current && !current.sending) finishIcon(current, false, "timeout 22/0")
                    }
                }
            }
        } catch (e: Exception) {
            finishIcon(current, false, e.message)
            throw e
        }
    }

    private fun finishIcon(current: IconUpload, success: Boolean, detail: String? = null) {
        if (icon !== current) return
        icon = null
        log("Icon upload ${current.pkg} success=$success ${detail.orEmpty()}")
        current.finished(success)
    }

    private fun checkReady() {
        check(session.state == BandSession.State.Authenticated && session.protocolVersion >= 2) {
            "Cần kết nối và xác thực với vòng qua V2"
        }
    }

    fun listApps() = synchronized(session) {
        checkReady()
        session.sendCommand(RpkProtocol.list(), what = "20/0 Liệt kê app")
    }

    fun installRpk(file: RpkFile) = synchronized(session) {
        checkReady()
        check(install == null) { "Đang cài app khác" }
        check(icon == null) { "Đang tải biểu tượng thông báo" }
        check(!messagePending) { "Đang chờ vòng trả lời" }
        val current = Install(file)
        install = current
        onInstall(InstallProgress())
        try {
            session.sendCommand(RpkProtocol.install(file), what = "20/1 Cài ${file.id} v${file.versionCode} (${file.data.size} B)") {
                awaitReply(current)
            }
        } catch (e: Exception) {
            failInstall()
            throw e
        }
    }

    // Only time out a missing reply. A slow transfer can keep writing chunks for longer.
    private fun awaitReply(current: Install) {
        val stage = current.stage
        schedule(60_000) {
            synchronized(session) {
                if (install === current && current.stage == stage) {
                    log("Quá thời gian chờ vòng phản hồi khi cài app ($stage)")
                    failInstall()
                }
            }
        }
    }

    private fun failInstall() {
        if (install == null) return
        install = null
        onInstall(InstallProgress(result = "Vòng không nhận bản cài. Hãy thử lại."))
    }

    fun launchApp(id: String) = synchronized(session) {
        checkReady()
        val app = requireNotNull(apps.find { it.id == id }) { "Chưa cài ứng dụng trên vòng" }
        session.sendCommand(RpkProtocol.launch(app), what = "20/4 Mở $id")
    }

    fun deleteApp(id: String) = request(Action(id, null))
    fun sendMessage(id: String, payload: ByteArray) = request(Action(id, payload.copyOf()))

    private fun request(action: Action) = synchronized(session) {
        checkReady()
        // The UI progress callback runs on another thread. Close the race with the sender here.
        check(action.payload == null || install == null) { "Đang cài app trên vòng" }
        require(action.id.isNotBlank()) { "Thiếu mã app" }
        check(lookup == null && launching == null) { "Đang chờ vòng trả lời" }
        val app = apps.find { it.id == action.id }
        if (app == null) {
            lookup = action
            listApps()
        } else perform(action, app)
    }

    private fun perform(action: Action, app: BandApp) {
        if (action.payload == null) {
            session.sendCommand(RpkProtocol.delete(app), what = "20/3 Xóa ${app.id}")
            return
        }
        val message = RpkProtocol.message(app, action.payload)
        require(message.size <= 65533) { "Tin nhắn quá dài" }
        val pending = PendingMessage(app, message, action.payload)
        if (openApp == app.id) {
            // Already open: send straight away so updates flow every second. Refresh LAUNCH now and then
            // in case the user left the app; the band ignores it when the app is already in front.
            if (clock() - lastLaunchMs > RELAUNCH_MS) {
                lastLaunchMs = clock()
                session.sendCommand(RpkProtocol.launch(app), what = "20/4 Mở lại ${app.id}")
            }
            session.sendCommand(message, what = "20/8 Gửi tới ${app.id}") { onMessageSent(app, action.payload) }
            return
        }
        launching = pending
        lastLaunchMs = clock()
        session.sendCommand(RpkProtocol.launch(app), what = "20/4 Mở ${app.id}") {
            // Band 9/10 may silently ignore LAUNCH when the app is already open.
            schedule(4000) {
                synchronized(session) {
                    if (launching === pending) {
                        log("Không nhận 20/6 sau 4 giây, vẫn gửi tới ${app.id}")
                        deliver(pending)
                    }
                }
            }
        }
    }

    private fun deliver(pending: PendingMessage) {
        val app = pending.app
        launching = null
        session.sendCommand(pending.command, what = "20/8 Gửi tới ${app.id}") {
            onMessageSent(app, pending.payload)
        }
        openApp = app.id
    }

    /** Ends the message session, e.g. when navigation stops. */
    fun endSession(id: String) = synchronized(session) {
        val app = apps.find { it.id == id } ?: return@synchronized
        openApp = null
        session.sendCommand(RpkProtocol.phoneStatus(app, false), what = "20/7 Kết thúc phiên ${app.id}")
    }

    /** Called by BandSession.onCommand. Returns false for unrelated traffic. */
    fun handle(cmd: XiaomiCommands.Parsed): Boolean = synchronized(session) {
        if (session.state != BandSession.State.Authenticated || session.protocolVersion < 2) return false
        val uploadAck = cmd.type == 22 && cmd.subtype == 0 &&
            (install?.stage == Stage.UPLOAD || icon?.sending == false)
        if (cmd.type != 20 && !uploadAck) {
            return false
        }
        try {
            val status = cmd.status() ?: 0
            require(status == 0L) { "status=$status" }
            if (cmd.type == 22) {
                startUpload(requireNotNull(cmd.message.message(24)?.message(2)) { "Thiếu DataUploadAck" })
            } else {
                val rpk = cmd.message.message(22)
                when (cmd.subtype) {
                    RpkProtocol.LIST -> updateApps(RpkProtocol.apps(rpk))
                    RpkProtocol.INSTALL -> {
                        val current = install?.takeIf { it.stage == Stage.PREPARE } ?: return true
                        val code = rpk?.message(3)?.long(1)
                        require(code == 0L) { "Vòng từ chối cài, cmd=$code" }
                        current.stage = Stage.UPLOAD
                        session.sendCommand(RpkProtocol.upload(current.file), what = "22/0 Yêu cầu tải RPK") {
                            awaitReply(current)
                        }
                    }
                    RpkProtocol.INSTALLED -> {
                        val code = rpk?.message(4)?.long(1)
                        val result = when (code) {
                            0L -> "thành công"
                            1L -> "thất bại"
                            2L -> "xác minh thất bại"
                            else -> "kiểm tra lại danh sách app"
                        }
                        log("Kết quả cài ${install?.file?.id.orEmpty()}: $result (code=$code)")
                        val completed = install != null
                        install = null
                        if (completed) onInstall(InstallProgress(100, "Kết quả cài: $result."))
                        openApp = null
                        listApps()
                    }
                    RpkProtocol.DELETE -> {
                        log("Vòng đã trả lời yêu cầu xóa app")
                        listApps()
                    }
                    RpkProtocol.REQUEST_STATUS -> {
                        val info = rpk?.message(5)
                        val id = info?.bytes(1)?.decodeToString()
                        if (id != null && id == companionId && info.bytes(2) != null)
                            connected(BandApp.decode(info))
                        launching?.let { if (id == null || id == it.app.id) deliver(it) }
                    }
                    RpkProtocol.FROM_WATCH -> {
                        val msg = requireNotNull(rpk?.message(9))
                        val app = BandApp.decode(requireNotNull(msg.message(1)))
                        val data = requireNotNull(msg.bytes(2))
                        log("20/9 ${app.id} (${data.size} B): ${data.decodeToString()}")
                        onMessage(app, data)
                    }
                    else -> return false
                }
            }
        } catch (e: IllegalArgumentException) {
            if (uploadAck && icon != null) finishIcon(requireNotNull(icon), false, e.message)
            else if (uploadAck || cmd.subtype in 1..2) failInstall()
            if (cmd.type == 20 && cmd.subtype == RpkProtocol.LIST) lookup = null
            log("Lỗi ${cmd.type}/${cmd.subtype}: ${e.message}")
        }
        true
    }

    // AstroBox-NG-Module-Core/src/device/xiaomi/components/thirdparty_app.rs:
    // 20/6 asks whether the phone is listening. Reply even if Vela opened independently.
    private fun connected(app: BandApp) {
        session.sendCommand(RpkProtocol.phoneStatus(app, true), what = "20/7 Interconnect CONNECTED ${app.id}")
    }

    private fun updateApps(list: List<BandApp>) {
        val previous = apps.find { it.id == companionId }
        apps = list
        log("Trên vòng có ${list.size} app")
        list.forEach { log("${it.id} sha=${it.sha.toHex()} name=${it.name} versionCode=${it.versionCode}") }
        // Also sync once we have a fingerprint after reconnect (an already open app may not ask again).
        list.find { it.id == companionId && !it.sha.contentEquals(previous?.sha) }?.let(::connected)
        onApps(list)
        val action = lookup ?: return
        lookup = null
        val app = list.find { it.id == action.id }
        if (app == null) log("Không có ${action.id} trên vòng") else perform(action, app)
    }

    private fun startUpload(ack: ProtoMessage) {
        val current = install
        val image = icon
        val data = image?.data ?: requireNotNull(current).file.data
        val md5 = image?.md5 ?: requireNotNull(current).file.md5
        val label = image?.let { "icon ${it.pkg}" } ?: requireNotNull(current).file.id
        val type = if (image == null) RpkProtocol.RPK_TYPE else RpkProtocol.ICON_TYPE
        val errno = ack.long(2) ?: 0
        require(errno == 0L) { "Vòng từ chối tải, errno=$errno" }
        ack.bytes(1)?.let { require(it.contentEquals(md5)) { "MD5 không khớp" } }
        val resume = ack.long(4) ?: 0
        val size = ack.long(5) ?: 2048
        require(resume in 0..data.size.toLong()) { "Vị trí tiếp tục không hợp lệ: $resume" }
        require(size in 5..65533) { "chunkSize không hợp lệ: $size" }
        val payload = RpkProtocol.payload(data, md5, resume.toInt(), type)
        val chunks = RpkProtocol.chunks(payload, size.toInt()) {
            log("Gửi $label: $it%")
            if (image != null && it == 100) {
                schedule(15_000) {
                    synchronized(session) { finishIcon(image, false, "timeout ACK") }
                }
            }
            if (current != null && install === current) {
                onInstall(InstallProgress(it))
                if (it == 100) awaitReply(current)
            }
        }
        log("Gửi $label từ byte $resume, chunkSize=$size")
        if (image != null) {
            image.sending = true
            session.sendChunks(chunks) { finishIcon(image, true) }
        } else {
            requireNotNull(current).stage = Stage.RESULT
            session.sendChunks(chunks)
        }
    }

    private companion object {
        const val RELAUNCH_MS = 60_000L
    }
}
