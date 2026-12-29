package com.nuvio.tv.core.donate

/**
 * Offline EMVCo / NAPAS VietQR 24/7 payload builder (CRC-16/CCITT-FALSE).
 * Pre-fills bank BIN, account number, minimum donate amount, and the TV's `NUVIO <CODE>` memo
 * so any Vietnamese banking app scans and populates all transfer fields automatically.
 */
object VietQrPayloadBuilder {

    const val DEFAULT_BANK_BIN = "970422" // MB Bank
    const val DEFAULT_ACCOUNT_NO = "0376939688"
    private const val NAPAS_GUID = "A000000727"
    private const val SERVICE_FAST_ACCOUNT = "QRIBFTTA"
    private const val CURRENCY_VND = "704"
    private const val COUNTRY_VN = "VN"

    fun build(
        bankBin: String = DEFAULT_BANK_BIN,
        accountNo: String = DEFAULT_ACCOUNT_NO,
        amountVnd: Long? = null,
        memo: String? = null
    ): String {
        val cleanBin = bankBin.trim()
        val cleanAccount = accountNo.trim()
        val cleanMemo = memo?.trim()?.takeIf { it.isNotEmpty() }?.take(50)
        val hasAmount = amountVnd != null && amountVnd > 0L
        val isDynamic = hasAmount || cleanMemo != null

        val beneficiary = tlv("00", cleanBin) + tlv("01", cleanAccount)
        val merchantAccount = tlv("00", NAPAS_GUID) +
            tlv("01", beneficiary) +
            tlv("02", SERVICE_FAST_ACCOUNT)

        val body = buildString {
            append(tlv("00", "01"))
            append(tlv("01", if (isDynamic) "12" else "11"))
            append(tlv("38", merchantAccount))
            append(tlv("53", CURRENCY_VND))
            if (hasAmount) {
                append(tlv("54", amountVnd.toString()))
            }
            append(tlv("58", COUNTRY_VN))
            if (cleanMemo != null) {
                append(tlv("62", tlv("08", cleanMemo)))
            }
            append("6304")
        }
        return body + crc16CcittFalse(body.toByteArray(Charsets.UTF_8))
    }

    private fun tlv(tag: String, value: String): String {
        val byteLen = value.toByteArray(Charsets.UTF_8).size
        return "$tag${byteLen.toString().padStart(2, '0')}$value"
    }

    internal fun crc16CcittFalse(bytes: ByteArray): String {
        var crc = 0xFFFF
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }
}
