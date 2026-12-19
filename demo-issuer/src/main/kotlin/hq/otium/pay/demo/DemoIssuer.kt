package hq.otium.pay.demo

import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

/**
 * TEST-ONLY offline stand-in for pay-server's issuer, so the demo APK taps with no network.
 * Same key chain, cryptogram check, ATC replay check and money rules; in memory, one fixed card, never revoked.
 * Returns the ISO 8583 code pay-server would send: 0 approved, 5 do not honour, else TapPolicy's.
 */
class DemoIssuer(val limits: Limits = DEMO_LIMITS) {
	data class Limits(val perTapMax: Long?, val dailyMax: Long?, val tapsPerHour: Long?)

	private class Approval(val amount: Long, val at: Instant)

	/** The one card this issuer knows. */
	val card: DemoCard = TEST_ONLY_CARD

	private val mkAc = OtiumHmac.deriveMkAc(TEST_ONLY_IMK, card.pan, card.psn)
	private val approvals = mutableListOf<Approval>()
	private var lastAtc = 0

	/** The single-use key the phone gets for this ATC (pay-server sends it wrapped; the demo hands it over raw). */
	fun atcKey(atc: Int): ByteArray = OtiumHmac.deriveAtcKey(mkAc, card.pan, card.psn, atc)

	/** Decides one tap from its data objects (SIGNED_TAGS plus 9F26), as pay-server's authorise does. */
	fun authorise(tags: Map<String, ByteArray>, now: Instant): Int {
		val atc = tags.getValue("9F36").fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
		if (atc <= lastAtc) return DO_NOT_HONOUR
		val expected = OtiumHmac.cryptogram(atcKey(atc), SIGNED_TAGS.map(tags::getValue))
		if (!MessageDigest.isEqual(expected, tags.getValue("9F26"))) return DO_NOT_HONOUR
		// Reason: a genuine tap spends its ATC whatever the decision, as the TEE spends the key
		lastAtc = atc
		val amount = tags.getValue("9F02").joinToString("") { "%02X".format(it) }.toLong()
		val code = TapPolicy.declineCode(
			revoked = false,
			inCardCurrency = tags.getValue("5F2A").contentEquals(CARD_CURRENCY),
			amount = amount,
			perTapMax = limits.perTapMax,
			dailyMax = limits.dailyMax,
			dayTotal = approvals.filter { it.at > now - DAY }.sumOf { it.amount },
			tapsPerHour = limits.tapsPerHour,
			hourTaps = approvals.count { it.at > now - HOUR }.toLong(),
		)
		if (code == 0) approvals += Approval(amount, now)
		return code
	}

	companion object {
		const val DO_NOT_HONOUR = 5
		val DEMO_LIMITS = Limits(perTapMax = 5000, dailyMax = 20000, tapsPerHour = 5)
		/** The 11 values 9F26 covers, in order (contract 2). */
		val SIGNED_TAGS = listOf("9F02", "9F03", "9F1A", "95", "5F2A", "9A", "9C", "9F37", "82", "9F36", "9F10")

		/** TEST-ONLY: public, the same IMK as pay-server's loop test. Never a real issuer key. */
		val TEST_ONLY_IMK: ByteArray = "0123456789ABCDEFFEDCBA9876543210".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

		/** TEST-ONLY: Visa's public test PAN. */
		val TEST_ONLY_CARD = DemoCard(pan = "4761739001010010", psn = "01", expiry = "2912")

		private val CARD_CURRENCY = byteArrayOf(0x08, 0x40) // USD
		private val DAY = Duration.ofHours(24)
		private val HOUR = Duration.ofHours(1)
	}
}

/** The demo card's identity. expiry is YYMM. */
data class DemoCard(val pan: String, val psn: String, val expiry: String)
