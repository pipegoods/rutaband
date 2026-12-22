package co.rutaband.band.protocol

import java.time.ZonedDateTime

/**
 * Protobuf field numbers of the Xiaomi wearable protocol, as used by Gadgetbridge (xiaomi.proto).
 * Command { type=1, subtype=2, auth=3, ..., status=100 }
 * Auth { userId=7, status=8, appVerify=30, deviceVerify=31, appConfirm=32, authStep4=33 }
 */
object XiaomiCommands {
    const val TYPE_AUTH = 1
    const val AUTH_NONCE = 26
    const val AUTH_CONFIRM = 27
    private const val TYPE_SYSTEM = 2
    private const val CMD_CLOCK = 3

    private const val F_TYPE = 1
    private const val F_SUBTYPE = 2
    private const val F_AUTH = 3
    private const val F_SYSTEM = 4

    private const val AUTH_APP_VERIFY = 30
    private const val AUTH_DEVICE_VERIFY = 31
    private const val AUTH_APP_CONFIRM = 32

    fun command(type: Int, subtype: Int, configure: ProtoWriter.() -> Unit = {}): ByteArray =
        ProtoWriter().uint(F_TYPE, type.toLong()).uint(F_SUBTYPE, subtype.toLong()).apply(configure).toByteArray()

    /**
     * Command { type=1 (2), subtype=2 (3), system=4 } -> System { clock=4 }
     * Clock { date=1, time=2, timezone=3, isNot24hour=4 }
     * Date { year=1, month=2, day=3 }, Time { hour=1, minute=2, second=3, millisecond=4 }
     * TimeZone { zoneOffset=1, dstOffset=2, name=3 }. Both offsets are sint32 quarter-hours.
     * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/b7bbf2c3b58bac46f7403ffbac421506d2b4428c/GBProtobufGenerator/src/main/proto/xiaomi.proto
     * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/b7bbf2c3b58bac46f7403ffbac421506d2b4428c/GBProtobufGenerator/src/main/proto/xiaomi/wear_system.proto
     * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/b7bbf2c3b58bac46f7403ffbac421506d2b4428c/GBProtobufGenerator/src/main/proto/xiaomi/wear_common.proto
     * https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/b7bbf2c3b58bac46f7403ffbac421506d2b4428c/app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiSystemService.java
     */
    fun clockCommand(now: ZonedDateTime, is24Hour: Boolean): ByteArray = command(TYPE_SYSTEM, CMD_CLOCK) {
        val date = ProtoWriter().uint(1, now.year.toLong()).uint(2, now.monthValue.toLong())
            .uint(3, now.dayOfMonth.toLong())
        val time = ProtoWriter().uint(1, now.hour.toLong()).uint(2, now.minute.toLong())
            .uint(3, now.second.toLong()).uint(4, now.nano / 1_000_000L)
        val standard = now.zone.rules.getStandardOffset(now.toInstant()).totalSeconds
        val zone = ProtoWriter().uint(1, encodedOffset(standard))
            .uint(2, encodedOffset(now.offset.totalSeconds - standard)).string(3, now.zone.id)
        val clock = ProtoWriter().message(1, date).message(2, time).message(3, zone)
            .uint(4, if (is24Hour) 0 else 1)
        message(F_SYSTEM, ProtoWriter().message(4, clock))
    }

    private fun encodedOffset(seconds: Int): Long {
        val blocks = seconds / (15 * 60)
        return ((blocks shl 1) xor (blocks shr 31)).toLong() // protobuf sint32 ZigZag
    }

    /** Auth step 1: Command{1, 26, auth{appVerify{nonce}}}. */
    fun nonceCommand(phoneNonce: ByteArray): ByteArray = command(TYPE_AUTH, AUTH_NONCE) {
        message(F_AUTH, ProtoWriter().message(AUTH_APP_VERIFY, ProtoWriter().bytes(1, phoneNonce)))
    }

    /** Companion-device info sent encrypted in step 3 (field 2 is a float in the proto). */
    fun companionDevice(apiLevel: Int, phoneModel: String, region: String): ByteArray =
        ProtoWriter()
            .uint(1, 0)
            .float(2, apiLevel.toFloat())
            .string(3, phoneModel)
            .uint(4, 224)
            .string(5, region)
            .toByteArray()

    /** Auth step 3: Command{1, 27, auth{appConfirm{encryptedNonces, encryptedDeviceInfo}}}. */
    fun confirmCommand(encryptedNonces: ByteArray, encryptedDeviceInfo: ByteArray): ByteArray =
        command(TYPE_AUTH, AUTH_CONFIRM) {
            message(
                F_AUTH,
                ProtoWriter().message(
                    AUTH_APP_CONFIRM,
                    ProtoWriter().bytes(1, encryptedNonces).bytes(2, encryptedDeviceInfo)
                )
            )
        }

    data class Parsed(val type: Int, val subtype: Int, val message: ProtoMessage) {
        /** Watch nonce and hmac from auth.deviceVerify, when present. */
        fun watchNonce(): Pair<ByteArray, ByteArray>? {
            val dv = message.message(F_AUTH)?.message(AUTH_DEVICE_VERIFY) ?: return null
            val nonce = dv.bytes(1) ?: return null
            val hmac = dv.bytes(2) ?: return null
            return nonce to hmac
        }

        fun authStatus(): Long? = message.message(F_AUTH)?.long(8)
        fun status(): Long? = message.long(100)
    }

    fun parse(bytes: ByteArray): Parsed? {
        val m = ProtoMessage.tryParse(bytes) ?: return null
        val type = m.long(F_TYPE)?.toInt() ?: return null
        return Parsed(type, m.long(F_SUBTYPE)?.toInt() ?: 0, m)
    }
}
