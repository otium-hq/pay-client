package hq.otium.pay

/** What the demo shows for an issuer's ISO 8583 code: one big headline, the reason under it when declined. */
class DemoOutcome(val headline: String, val reason: String?) {
	companion object {
		fun of(code: Int): DemoOutcome = when (code) {
			0 -> DemoOutcome("Approved", null)
			// Reason: pay-server sends 05 for a forged cryptogram or a replayed ATC alike, on purpose
			5 -> DemoOutcome("Declined", "Card check failed")
			57 -> DemoOutcome("Declined", "Not the card's currency")
			61 -> DemoOutcome("Declined", "Over the amount limit")
			62 -> DemoOutcome("Declined", "Card revoked")
			65 -> DemoOutcome("Declined", "Too many taps this hour")
			else -> DemoOutcome("Declined", "Code $code")
		}
	}
}
