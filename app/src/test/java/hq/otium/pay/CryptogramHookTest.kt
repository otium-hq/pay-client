package hq.otium.pay

import emvcardsimulator.api.EmvCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** otium-hmac: HceCard fills 9F26 with HMAC-SHA256 over the 11 contract data objects, keyed per ATC. */
class CryptogramHookTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private val gpo = "80A8000023 8321 36004000 000000001000 000000000000 0840 0000000000 0840 261207 00 12345678 00"
	private val data = CardData("4761739001010010", "01", "2912", "otium-hmac", null)

	private fun card(signer: CryptogramSigner): HceCard =
		HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).also { CardPersonaliser.personalise(it, data, 0); it.reset() }, signer)

	private val softwareKey = CryptogramSigner { _, input ->
		Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(ByteArray(32) { it.toByte() }, "HmacSHA256")); doFinal(input).copyOf(8) }
	}

	@Test
	fun gpoCarriesHmacCryptogramForTheTapsAtc() {
		// Arrange
		var signedAtc = -1
		val card = card { atc, input -> signedAtc = atc; softwareKey.sign(atc, input) }
		card.process(hex("00A4040007A000000003101000"))

		// Act
		val response = card.process(hex(gpo)).hex()

		// Assert: 9F02 9F03 9F1A 95 5F2A 9A 9C 9F37 from the PDOL data, then 82 9F36 9F10 from the response
		assertTrue(response, response.contains("9F2608D962A23A6853D6F8"))
		assertTrue(response, response.endsWith("9000"))
		assertEquals(1, signedAtc)
	}

	@Test
	fun noKeyForTheAtcRefusesTheTap() {
		// Arrange
		val card = card { _, _ -> null }
		card.process(hex("00A4040007A000000003101000"))

		// Act
		val response = card.process(hex(gpo)).hex()

		// Assert
		assertEquals("6985", response)
	}

}
