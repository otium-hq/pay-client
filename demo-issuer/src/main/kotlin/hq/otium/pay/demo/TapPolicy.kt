package hq.otium.pay.demo

/**
 * Port of pay-server's tap_policy.policy_decline_code, the rules PastaLean proves.
 * Kept honest by tap-policy-vector.json: change the rules in pay-server first, then here.
 */
object TapPolicy {
	/** ISO 8583 code of the first rule a genuine tap breaks: 0 pass, 62 revoked, 57 not the card's currency, 61 over an amount limit, 65 over the taps per hour. */
	fun declineCode(revoked: Boolean, inCardCurrency: Boolean, amount: Long, perTapMax: Long?, dailyMax: Long?, dayTotal: Long, tapsPerHour: Long?, hourTaps: Long): Int {
		require(amount >= 0 && dayTotal >= 0 && hourTaps >= 0) { "amount, dayTotal and hourTaps can't be negative" }
		return when {
			revoked -> 62
			!inCardCurrency -> 57
			(perTapMax != null && amount > perTapMax) || (dailyMax != null && dayTotal + amount > dailyMax) -> 61
			tapsPerHour != null && hourTaps >= tapsPerHour -> 65
			else -> 0
		}
	}
}
