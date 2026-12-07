package hq.otium.pay

import emvcardsimulator.api.ApduScript
import emvcardsimulator.api.EmvCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HceCardTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }

	private fun simulatorCard(): EmvCard = EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
		personalize(ApduScript.bundled("card_setup_ppse_apdus.yaml"))
		personalize(ApduScript.bundled("card_setup_app_apdus.yaml"))
		reset()
	}

	@Test
	fun contactlessFlowReturnsArqc() {
		// Arrange
		val card = HceCard(simulatorCard())
		val cdol1 = "00 00 00 00 01 00 00 00 00 00 00 00 02 46 00 00 00 00 00 09 78 26 10 04 00 12 34 56 78"

		// Act
		card.process(hex("00 A4 04 00 0E 32 50 41 59 2E 53 59 53 2E 44 44 46 30 31 00")) // SELECT PPSE
		card.process(hex("00 A4 04 00 07 AF FF FF FF FF 12 34 00")) // SELECT AID
		card.process(hex("80 A8 00 00 02 83 00 00")) // GPO
		val genAc = card.process(hex("80 AE 80 00 1D $cdol1 00")) // GENERATE AC, ARQC requested

		// Assert
		assertEquals("9000", genAc.copyOfRange(genAc.size - 2, genAc.size).hex())
		// CID 9F27 = 80 means ARQC; 9F26 holds the cryptogram
		assertTrue(genAc.hex(), genAc.hex().contains("9F270180"))
		assertTrue(genAc.hex(), genAc.hex().contains("9F2608"))
	}

	@Test
	fun deactivationDropsSelectedApplication() {
		// Arrange
		val card = HceCard(simulatorCard())
		card.process(hex("00 A4 04 00 07 AF FF FF FF FF 12 34 00"))

		// Act
		card.deactivated() // phone left the reader field

		// Assert: GPO is refused until the reader selects an application again
		val gpo = card.process(hex("80 A8 00 00 02 83 00 00"))
		assertNotEquals("9000", gpo.copyOfRange(gpo.size - 2, gpo.size).hex())
	}

	@Test
	fun deactivationReportsAtc() {
		// Arrange
		val card = HceCard(simulatorCard())
		card.process(hex("00 A4 04 00 07 AF FF FF FF FF 12 34 00"))
		card.process(hex("80 A8 00 00 02 83 00 00")) // GPO increments the ATC

		// Act
		val atc = card.deactivated()

		// Assert: base script sets ATC 00F0
		assertEquals(0x00F1, atc)
	}
}
