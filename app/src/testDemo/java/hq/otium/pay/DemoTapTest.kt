package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class DemoTapTest {
	private val now = Instant.parse("2026-12-12T12:00:00Z")

	@Test
	fun approvesTapsEachWithTheNextSingleUseKey() {
		// Arrange
		val demo = DemoTap()

		// Act
		val actual = listOf(demo.tap(500, now), demo.tap(700, now)).map { it.code to it.atc }

		// Assert
		assertEquals(listOf(0 to 1, 0 to 2), actual)
	}

	@Test
	fun declinesATapOverThePerTapLimit() {
		// Arrange
		val demo = DemoTap()

		// Act
		val actual = demo.tap(5001, now).code

		// Assert
		assertEquals(61, actual)
	}

	@Test
	fun declinesTheTapAfterTheHourlyCount() {
		// Arrange
		val demo = DemoTap()
		repeat(5) { demo.tap(100, now) }

		// Act
		val actual = demo.tap(100, now).code

		// Assert
		assertEquals(65, actual)
	}

	@Test
	fun demoHasWhatProdExcludesDemoTestLooksFor() {
		// Arrange: the names ProdExcludesDemoTest checks, so that test can't pass on a typo
		val names = listOf("hq.otium.pay.demo.DemoIssuer", "hq.otium.pay.demo.OtiumHmac", "hq.otium.pay.DemoTap")

		// Act
		val actual = names.filter { runCatching { Class.forName(it) }.isSuccess }

		// Assert
		assertEquals(names, actual)
	}
}
