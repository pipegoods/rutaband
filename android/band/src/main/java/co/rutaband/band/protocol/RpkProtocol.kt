package co.rutaband.band.protocol

/*
 * Wire fields verified against Gadgetbridge master (GBProtobufGenerator):
 * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/branch/master/GBProtobufGenerator/src/main/proto/xiaomi.proto
 * Command: type 1, subtype 2, rpk 22, dataUpload 24, status 100.
 * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/branch/master/GBProtobufGenerator/src/main/proto/xiaomi/wear_thirdparty_app.proto
 * Rpk: list 1 (repeated info 1), install info 2 (id 1, versionCode 2, size 3),
 * start 3 (cmd 1), result 4 (code 1), delete/status request 5, launch 6, status 8, message 9.
 * InfoList: id 1, sha 2, versionCode 3, canRemove 4, name 5. Launch/status/message:
 * app 1 (id 1, sha 2), uri/status/payload 2 respectively.
 * AstroBox identifies version fields, result, canRemove and the incoming message (20/9):
 * https://github.com/AstralSightStudios/AstroBox-NG-Module-Pb/blob/main/protos/xiaomi/wear_thirdparty_app.proto
 * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/branch/master/GBProtobufGenerator/src/main/proto/xiaomi/wear_mass.proto
 * DataUpload: request 1 (type 1, md5 2, size 3), ack 2 (md5 1, errno 2, resume 4, chunk 5).
 */

import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

class RpkFile private constructor(val id: String, val versionCode: Long, val data: ByteArray) {
    val md5: ByteArray = MessageDigest.getInstance("MD5").digest(data)

    companion object {
        fun read(file: File): RpkFile {
            val manifest = ZipFile(file).use { zip ->
                val entry = requireNotNull(zip.getEntry("manifest.json")) { "Thiếu manifest.json" }
                require(entry.size in 1..1_048_576) { "Kích thước manifest.json không hợp lệ" }
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            }
            val id = manifest.get("package") as? String
            require(!id.isNullOrBlank()) { "Thiếu package trong manifest.json" }
            val version = manifest.get("versionCode").toString().toLongOrNull()
            require(version != null && version in 0..0xffff_ffffL) { "versionCode không hợp lệ" }
            return RpkFile(id, version, file.readBytes())
        }
    }
}

class BandApp(
    val id: String,
    val sha: ByteArray,
    val versionCode: Long? = null,
    val canRemove: Boolean? = null,
    val name: String? = null,
) {
    internal fun reference() = ProtoWriter().string(1, id).bytes(2, sha)

    companion object {
        internal fun decode(info: ProtoMessage): BandApp {
            val id = info.bytes(1)?.decodeToString()
            require(!id.isNullOrBlank()) { "Thiếu mã app" }
            return BandApp(id, requireNotNull(info.bytes(2)) { "Thiếu SHA của $id" },
                info.long(3), info.long(4)?.let { it != 0L }, info.bytes(5)?.decodeToString())
        }
    }
}

internal object RpkProtocol {
    const val LIST = 0
    const val INSTALL = 1
    const val INSTALLED = 2
    const val DELETE = 3
    const val LAUNCH = 4
    const val REQUEST_STATUS = 6
    const val SYNC_STATUS = 7
    const val MESSAGE = 8
    const val FROM_WATCH = 9
    const val RPK_TYPE = 64
    const val ICON_TYPE = 50 // Gadgetbridge XiaomiDataUploadService.TYPE_NOTIFICATION_ICON

    fun list() = XiaomiCommands.command(20, LIST)

    fun apps(rpk: ProtoMessage?): List<BandApp> =
        rpk?.message(1)?.allBytes(1).orEmpty().map { BandApp.decode(ProtoMessage.parse(it)) }

    private fun command(subtype: Int, field: Int, body: ProtoWriter) =
        XiaomiCommands.command(20, subtype) { message(22, ProtoWriter().message(field, body)) }

    fun delete(app: BandApp) = command(DELETE, 5, app.reference())
    fun launch(app: BandApp) = command(LAUNCH, 6, ProtoWriter().message(1, app.reference()).string(2, app.id))
    fun message(app: BandApp, payload: ByteArray) =
        command(MESSAGE, 9, ProtoWriter().message(1, app.reference()).bytes(2, payload))
    // PhoneAppStatus.Status: CONNECTED=1, DISCONNECTED=2.
    fun phoneStatus(app: BandApp, connected: Boolean) =
        command(SYNC_STATUS, 8, ProtoWriter().message(1, app.reference()).uint(2, if (connected) 1 else 2))

    fun install(file: RpkFile) = command(INSTALL, 2,
        ProtoWriter().string(1, file.id).uint(2, file.versionCode).uint(3, file.data.size.toLong()))

    fun upload(file: RpkFile) = upload(RPK_TYPE, file.md5, file.data.size)

    fun upload(type: Int, md5: ByteArray, size: Int) = XiaomiCommands.command(22, 0) {
        val request = ProtoWriter().uint(1, type.toLong()).bytes(2, md5).uint(3, size.toLong())
        message(24, ProtoWriter().message(1, request))
    }

    /** Full file size and MD5 stay in the header even when only the tail is transferred. */
    fun payload(data: ByteArray, md5: ByteArray, resume: Int, type: Int = RPK_TYPE): ByteArray {
        require(resume in 0..data.size && md5.size == 16)
        val length = data.size - resume
        val buf = ByteBuffer.allocate(26 + length).order(LITTLE_ENDIAN)
        buf.put(0).put(type.toByte()).put(md5).putInt(data.size).put(data, resume, length)
        val crc = CRC32().apply { update(buf.array(), 0, buf.position()) }
        return buf.putInt(crc.value.toInt()).array()
    }

    /** Allocate the next chunk only when the transport has a free slot. */
    fun chunks(payload: ByteArray, chunkSize: Int, progress: (Int) -> Unit): Sequence<ByteArray> {
        require(chunkSize in 5..65533) { "chunkSize không hợp lệ: $chunkSize" }
        val capacity = chunkSize - 4
        val total = (payload.size - 1) / capacity + 1
        require(total in 1..65535) { "Quá nhiều phần: $total" }
        return sequence {
            var percent = -1
            for (part in 1..total) {
                val offset = (part - 1) * capacity
                val count = minOf(capacity, payload.size - offset)
                val chunk = ByteBuffer.allocate(4 + count).order(LITTLE_ENDIAN)
                yield(chunk.putShort(total.toShort()).putShort(part.toShort()).put(payload, offset, count).array())
                val next = part * 100 / total
                if (next != percent) progress(next)
                percent = next
            }
        }
    }
}
