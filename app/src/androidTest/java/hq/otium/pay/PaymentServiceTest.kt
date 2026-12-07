package hq.otium.pay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the card on ART: proves jcardsim and the simulator applets work on a real device, no reader needed.
 */
@RunWith(AndroidJUnit4::class)
class PaymentServiceTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }

	@Test
	fun contactlessFlowReturnsArqcOnDevice() {
		// Arrange
		// Reason: HostApduService builds a Handler in its constructor, so it needs a Looper thread
		lateinit var service: PaymentService
		InstrumentationRegistry.getInstrumentation().runOnMainSync { service = PaymentService() }
		val cdol1 = "00 00 00 00 01 00 00 00 00 00 00 00 02 46 00 00 00 00 00 09 78 26 10 04 00 12 34 56 78"

		// Act
		service.processCommandApdu(hex("00 A4 04 00 0E 32 50 41 59 2E 53 59 53 2E 44 44 46 30 31 00"), null)
		service.processCommandApdu(hex("00 A4 04 00 07 AF FF FF FF FF 12 34 00"), null)
		service.processCommandApdu(hex("80 A8 00 00 02 83 00 00"), null)
		val genAc = service.processCommandApdu(hex("80 AE 80 00 1D $cdol1 00"), null)

		// Assert
		assertEquals("9000", genAc.copyOfRange(genAc.size - 2, genAc.size).hex())
		assertTrue(genAc.hex(), genAc.hex().contains("9F270180"))
		assertTrue(genAc.hex(), genAc.hex().contains("9F2608"))
	}
}
