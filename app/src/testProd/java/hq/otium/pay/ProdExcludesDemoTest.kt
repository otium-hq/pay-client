package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Test

/** Runs on the prod classpath only: the TEST-ONLY issuer (IMK, software keys) and the demo flavor's code must be absent. */
class ProdExcludesDemoTest {
	private fun present(name: String) = runCatching { Class.forName(name) }.isSuccess

	@Test
	fun prodHasNoDemoIssuerAndNoDemoTap() {
		// Arrange
		val names = listOf("hq.otium.pay.demo.DemoIssuer", "hq.otium.pay.demo.OtiumHmac", "hq.otium.pay.DemoTap")

		// Act
		val actual = names.filter(::present)

		// Assert
		assertEquals(emptyList<String>(), actual)
	}
}
