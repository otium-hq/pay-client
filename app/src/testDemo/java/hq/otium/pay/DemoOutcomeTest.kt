package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Test

class DemoOutcomeTest {
	@Test
	fun namesEachIssuerCode() {
		// Arrange
		val expected = listOf(
			"Approved" to null,
			"Declined" to "Card check failed",
			"Declined" to "Not the card's currency",
			"Declined" to "Over the amount limit",
			"Declined" to "Card revoked",
			"Declined" to "Too many taps this hour",
		)

		// Act
		val actual = listOf(0, 5, 57, 61, 62, 65).map(DemoOutcome::of).map { it.headline to it.reason }

		// Assert
		assertEquals(expected, actual)
	}
}
