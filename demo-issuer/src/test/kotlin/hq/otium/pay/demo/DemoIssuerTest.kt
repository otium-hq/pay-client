package hq.otium.pay.demo

import hq.otium.pay.demo.Vectors.hex
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class DemoIssuerTest {
	private val now = Instant.parse("2026-12-12T12:00:00Z")

	/** A genuine tap's data objects: what the phone's card signs with the issuer's key for that ATC. */
	private fun tap(issuer: DemoIssuer, atc: Int, amount: Long, currency: String = "0840"): Map<String, ByteArray> {
		val tags = mapOf(
			"9F02" to "%012d".format(amount), "9F03" to "000000000000", "9F1A" to "0840", "95" to "0000000000",
			"5F2A" to currency, "9A" to "261212", "9C" to "00", "9F37" to "12345678",
			"82" to "0000", "9F36" to "%04X".format(atc), "9F10" to "06011203A00000",
		).mapValues { hex(it.value) }
		return tags + ("9F26" to OtiumHmac.cryptogram(issuer.atcKey(atc), DemoIssuer.SIGNED_TAGS.map(tags::getValue)))
	}

	@Test
	fun approvesAGenuineTapInsideTheLimits() {
		// Arrange
		val issuer = DemoIssuer()

		// Act
		val actual = issuer.authorise(tap(issuer, 1, 500), now)

		// Assert
		assertEquals(0, actual)
	}

	@Test
	fun declinesAForgedCryptogram() {
		// Arrange
		val issuer = DemoIssuer()
		val forged = tap(issuer, 1, 500) + ("9F26" to ByteArray(8))

		// Act
		val actual = issuer.authorise(forged, now)

		// Assert
		assertEquals(5, actual)
	}

	@Test
	fun declinesAReplayedAtc() {
		// Arrange
		val issuer = DemoIssuer()
		issuer.authorise(tap(issuer, 1, 500), now)

		// Act
		val actual = issuer.authorise(tap(issuer, 1, 500), now)

		// Assert
		assertEquals(5, actual)
	}

	@Test
	fun declinesAnotherCurrency() {
		// Arrange
		val issuer = DemoIssuer()

		// Act
		val actual = issuer.authorise(tap(issuer, 1, 500, currency = "0978"), now)

		// Assert
		assertEquals(57, actual)
	}

	@Test
	fun countsEarlierApprovalsAgainstTheRollingDailyLimit() {
		// Arrange
		val issuer = DemoIssuer(DemoIssuer.Limits(perTapMax = null, dailyMax = 1000, tapsPerHour = null))
		issuer.authorise(tap(issuer, 1, 600), now.minusSeconds(23 * 3600))
		issuer.authorise(tap(issuer, 2, 300), now.minusSeconds(25 * 3600))

		// Act: 600 still in the 24 h window, the 300 has dropped out
		val actual = listOf(issuer.authorise(tap(issuer, 3, 401), now), issuer.authorise(tap(issuer, 4, 400), now))

		// Assert
		assertEquals(listOf(61, 0), actual)
	}
}
