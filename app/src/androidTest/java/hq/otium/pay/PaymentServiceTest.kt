package hq.otium.pay

import androidx.test.ext.junit.runners.AndroidJUnit4
import emvcardsimulator.api.EmvCard
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the personalised card on ART: proves jcardsim and the simulator applets work on a real device, no reader needed.
 */
@RunWith(AndroidJUnit4::class)
class PaymentServiceTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }

	@Test
	fun visaFlowReturnsArqcOnDevice() {
		// Arrange
		val data = CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5")
		val card = HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			CardPersonaliser.personalise(this, data, atc = 0)
			reset()
		})

		// Act
		card.process(hex("00A404000E325041592E5359532E444446303100")) // SELECT PPSE
		card.process(hex("00A4040007A000000003101000")) // SELECT Visa AID
		val gpo = card.process(hex("80A8000023 8321 36004000 000000001000 000000000000 0840 0000000000 0840 261207 00 12345678 00")).hex()

		// Assert: qVSDC returns the ARQC (9F26) in the GPO response
		assertTrue(gpo, gpo.endsWith("9000"))
		assertTrue(gpo, gpo.contains("9F2608"))
	}
}
