package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Test

class CardDataTest {
	@Test
	fun parsesCardSetupResponse() {
		// Arrange
		val json = """{"pan":"4761739001010010","psn":"01","expiry":"2912","profile":"visa-cvn18","mk_ac":"2F02C8B0E9CBC7B05B5167F7A1CDE6E5"}"""

		// Act
		val card = CardData.fromJson(json)

		// Assert
		assertEquals(CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5"), card)
	}
}
