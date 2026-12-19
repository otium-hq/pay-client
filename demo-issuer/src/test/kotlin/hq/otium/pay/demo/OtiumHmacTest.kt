package hq.otium.pay.demo

import hq.otium.pay.demo.Vectors.hex
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class OtiumHmacTest {
	private val vector = Vectors.load("otium-hmac-vector.json")

	@Test
	fun derivesMkAcWithEmvOptionA() {
		// Arrange
		val expected = vector.getString("mk_ac")

		// Act
		val actual = OtiumHmac.deriveMkAc(hex(vector.getString("imk")), vector.getString("pan"), vector.getString("psn"))

		// Assert
		assertEquals(expected, actual.hex())
	}

	@Test
	fun derivesTheAtcKeyWithHkdf() {
		// Arrange
		val expected = vector.getString("atc_key")

		// Act
		val actual = OtiumHmac.deriveAtcKey(hex(vector.getString("mk_ac")), vector.getString("pan"), vector.getString("psn"), vector.getInt("atc"))

		// Assert
		assertEquals(expected, actual.hex())
	}

	@Test
	fun cryptogramIsTruncatedHmacOverTheRawValues() {
		// Arrange
		val expected = vector.getString("expected_9F26")
		val values = vector.getJSONArray("data_objects").map { (it as JSONArray).getString(1) }

		// Act
		val actual = OtiumHmac.cryptogram(hex(vector.getString("hmac_key")), values.map(::hex))

		// Assert
		assertEquals(expected, actual.hex())
	}
}
