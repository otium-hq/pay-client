package hq.otium.pay.demo

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class TapPolicyTest {
	private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

	@Test
	fun everyCaseOfThePastaLeanProvenRulesMatches() {
		// Arrange
		val cases = Vectors.load("tap-policy-vector.json").getJSONArray("cases").map { it as JSONObject }
		val expected = cases.associate { it.getString("name") to it.getInt("expected") }

		// Act
		val actual = cases.associate {
			it.getString("name") to TapPolicy.declineCode(
				revoked = it.getBoolean("revoked"),
				inCardCurrency = it.getBoolean("in_card_currency"),
				amount = it.getLong("amount"),
				perTapMax = it.optLongOrNull("per_tap_max"),
				dailyMax = it.optLongOrNull("daily_max"),
				dayTotal = it.getLong("day_total"),
				tapsPerHour = it.optLongOrNull("taps_per_hour"),
				hourTaps = it.getLong("hour_taps"),
			)
		}

		// Assert
		assertEquals(15, cases.size)
		assertEquals(expected, actual)
	}
}
