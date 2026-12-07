package hq.otium.pay

import org.json.JSONObject

/**
 * Card issued by pay-server's POST /cards. Hex fields are uppercase without spaces; expiry is YYMM.
 */
data class CardData(val pan: String, val psn: String, val expiry: String, val profile: String, val mkAc: String) {
	companion object {
		fun fromJson(json: String): CardData = JSONObject(json).run {
			CardData(getString("pan"), getString("psn"), getString("expiry"), getString("profile"), getString("mk_ac"))
		}
	}
}
