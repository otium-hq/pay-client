package hq.otium.pay

import emvcardsimulator.api.ApduScript
import emvcardsimulator.api.EmvCard
import java.time.YearMonth

/**
 * Turns a pay-server card (CardData) into a simulator card that answers like a Visa contactless (qVSDC) card.
 * Online-only: no offline data authentication, the issuer checks the ARQC. `atc` is the last used ATC.
 * Profiles: otium-hmac (the phone; 9F26 comes from a Keystore key via HceCard) and visa-cvn18 (lab reference).
 */
object CardPersonaliser {
	private const val SIM_AID = "AF FF FF FF FF 12 34"
	private const val VISA_AID = "A0 00 00 00 03 10 10"
	private val PROFILE_SCRIPTS = listOf(
		"test/card_setup_ppse_apdus.yaml",
		"test/card_setup_app_apdus.yaml",
		"test/card_setup_app_visa_contactless_apdus.yaml",
	)
	// ISO 7813: 2 = online authorisation, 1 = no PIN restriction (taps are no-CVM)
	private const val SERVICE_CODE = "221"
	private val PROFILES = setOf("visa-cvn18", "otium-hmac")
	// Reason: otium-hmac cards hold no master key; the applet's own cryptogram is replaced by HceCard's signer
	private const val NO_MK_AC = "00000000000000000000000000000000"
	private const val TRACK2_DISCRETIONARY = "09999"

	fun personalise(card: EmvCard, data: CardData, atc: Int) {
		require(data.profile in PROFILES) { "Unsupported profile ${data.profile}" }
		// Reason: the sim's Visa profile is installed under a private AID; both AIDs are 7 bytes,
		// so swapping the text keeps every Lc valid, PPSE directory entry (4F) included
		for (name in PROFILE_SCRIPTS) {
			card.personalize(ApduScript.parse(scriptText(name).replace(SIM_AID, VISA_AID)))
		}
		card.personalize(ApduScript.parse(cardScript(data, atc)))
	}

	private fun scriptText(name: String): String =
		ApduScript::class.java.getResourceAsStream("/emvcardsimulator/scripts/$name")!!.use { it.readBytes().decodeToString() }

	private fun cardScript(data: CardData, atc: Int): String {
		val expiryDay = YearMonth.of(2000 + data.expiry.take(2).toInt(), data.expiry.takeLast(2).toInt()).atEndOfMonth().dayOfMonth
		val track2 = (data.pan + "D" + data.expiry + SERVICE_CODE + TRACK2_DISCRETIONARY).let { if (it.length % 2 == 1) it + "F" else it }
		return listOf(
			"00 A4 04 00 07 $VISA_AID",
			"80 00 00 07 10 ${data.mkAc ?: NO_MK_AC}", // MK_AC
			"80 00 00 08 01 02", // ARPC Method 2
			"80 00 00 19 02 01 12", // Visa CVN 18
			tag("00 5A", data.pan),
			tag("5F 34", data.psn),
			tag("5F 24", data.expiry + "%02d".format(expiryDay)),
			tag("00 57", track2),
			// Reason: the counter must keep rising across app restarts, so it's restored from storage
			tag("9F 36", "%04X".format(atc)),
			// Online-only: AIP without (f)DDA; GPO and record templates drop the ODA tags (9F4B, 9F69, 9F4A)
			tag("00 82", "0000"),
			"80 02 00 01 10 00 82 00 94 00 57 9F 10 9F 26 9F 27 9F 36 9F 6C",
			// AFL: SFI 3 record 1 (PAN, expiry), none for offline data authentication
			tag("00 94", "18010100"),
			"80 03 01 1C 12 5F 24 00 5A 5F 34 9F 07 00 8E 9F 0D 9F 0E 9F 0F 5F 28",
		).joinToString("") { "- req: '$it'\n  res: '90 00'\n" }
	}

	// SET DATA: 80 01 || tag (2 bytes, '00' before a one-byte tag) || Lc || value
	private fun tag(tag: String, value: String): String = "80 01 $tag %02X $value".format(value.length / 2)
}
