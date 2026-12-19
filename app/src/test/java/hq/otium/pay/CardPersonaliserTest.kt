package hq.otium.pay

import emvcardsimulator.api.ApduScript
import emvcardsimulator.api.EmvCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardPersonaliserTest {
	private val data = CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5")
	// PDOL: 9F66 TTQ, 9F02, 9F03, 9F1A, 95, 5F2A, 9A, 9C, 9F37
	private val gpo = "80A8000023 8321 36004000 000000001000 000000000000 0840 0000000000 0840 261207 00 12345678 00"

	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private fun arqc(gpoResponse: String): String = gpoResponse.substringAfter("9F2608").take(16)

	private fun personalised(atc: Int = 0): EmvCard = EmvCard(EmvCard.PROTOCOL_CONTACTLESS).also {
		CardPersonaliser.personalise(it, data, atc)
		it.reset()
	}

	@Test
	fun answersVisaAidWithIssuedPan() {
		// Arrange
		val card = personalised()

		// Act
		val ppse = card.transmit(hex("00A404000E325041592E5359532E444446303100")).hex()
		val select = card.transmit(hex("00A4040007A000000003101000")).hex()
		val response = card.transmit(hex(gpo)).hex()

		// Assert
		assertTrue(ppse, ppse.contains("4F07A0000000031010"))
		assertTrue(select, select.endsWith("9000"))
		assertTrue(response, response.endsWith("9000"))
		// Track 2: PAN D YYMM, service code 221
		assertTrue(response, response.contains("4761739001010010D2912221"))
		// Online-only: no Signed Dynamic Application Data
		assertTrue(response, !response.contains("9F4B"))
	}

	@Test
	fun arqcMatchesPayServerFixtureCard() {
		// Arrange: reference card built like pay-server's tests/fixtures/CaptureArqc.java (verified there with pyemv),
		// plus the online-only AIP (part of the MAC input) and GPO template
		val reference = EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			personalize(ApduScript.bundled("test/card_setup_ppse_apdus.yaml"))
			personalize(ApduScript.bundled("test/card_setup_app_apdus.yaml"))
			personalize(ApduScript.bundled("test/card_setup_app_visa_contactless_apdus.yaml"))
			personalize(ApduScript.parse("""
				- req: '00 A4 04 00 07 AF FF FF FF FF 12 34'
				  res: '90 00'
				- req: '80 00 00 07 10 ${data.mkAc}'
				  res: '90 00'
				- req: '80 01 00 5A 08 ${data.pan}'
				  res: '90 00'
				- req: '80 01 5F 34 01 ${data.psn}'
				  res: '90 00'
				- req: '80 00 00 08 01 02'
				  res: '90 00'
				- req: '80 00 00 19 02 01 12'
				  res: '90 00'
				- req: '80 01 00 82 02 00 00'
				  res: '90 00'
				- req: '80 02 00 01 10 00 82 00 94 00 57 9F 10 9F 26 9F 27 9F 36 9F 6C'
				  res: '90 00'
			""".trimIndent()))
			reset()
		}
		reference.transmit(hex("00A4040007AFFFFFFFFF123400"))
		val card = personalised(atc = 0x00F0) // the fixture's ATC, part of the MAC input
		card.transmit(hex("00A4040007A000000003101000"))

		// Act
		val referenceResponse = reference.transmit(hex(gpo)).hex()
		val expected = arqc(referenceResponse)
		val actual = arqc(card.transmit(hex(gpo)).hex())

		// Assert
		assertEquals(referenceResponse, 16, expected.length)
		assertEquals(expected, actual)
	}

	@Test
	fun continuesFromStoredAtc() {
		// Arrange
		val card = personalised(atc = 0x01F4)
		card.transmit(hex("00A4040007A000000003101000"))

		// Act
		val response = card.transmit(hex(gpo)).hex()

		// Assert: the tap uses the next ATC
		assertTrue(response, response.contains("9F360201F5"))
	}
}
