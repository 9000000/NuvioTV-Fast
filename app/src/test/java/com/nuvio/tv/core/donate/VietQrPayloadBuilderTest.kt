package com.nuvio.tv.core.donate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VietQrPayloadBuilderTest {

    @Test
    fun `static payload matches user MB Bank QR byte for byte`() {
        val expectedStatic =
            "00020101021138540010A00000072701240006970422011003769396880208QRIBFTTA53037045802VN6304840D"
        val built = VietQrPayloadBuilder.build(
            bankBin = VietQrPayloadBuilder.DEFAULT_BANK_BIN,
            accountNo = VietQrPayloadBuilder.DEFAULT_ACCOUNT_NO,
            amountVnd = null,
            memo = null
        )
        assertEquals(expectedStatic, built)
    }

    @Test
    fun `dynamic payload embeds amount, device memo, and valid CRC-16`() {
        val built = VietQrPayloadBuilder.build(
            bankBin = "970422",
            accountNo = "0376939688",
            amountVnd = 50_000L,
            memo = "NUVIO NV8K4P9M2X"
        )
        assertEquals(
            "00020101021238540010A00000072701240006970422011003769396880208QRIBFTTA53037045405500005802VN62200816NUVIO NV8K4P9M2X6304387E",
            built
        )
        assertTrue(built.contains("540550000"))
        assertTrue(built.contains("NUVIO NV8K4P9M2X"))
    }
}
