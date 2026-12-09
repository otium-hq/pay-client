package hq.otium.pay

import org.json.JSONObject

/**
 * Card issued by pay-server's POST /cards. Hex fields are uppercase without spaces; expiry is YYMM.
 * mkAc is only set for the lab profile visa-cvn18; otium-hmac cards never hold a master key.
 */
data class CardData(val pan: String, val psn: String, val expiry: String, val profile: String, val mkAc: String?) {
	companion object {
		fun fromJson(json: String): CardData = JSONObject(json).run {
			CardData(getString("pan"), getString("psn"), getString("expiry"), getString("profile"), optString("mk_ac").ifEmpty { null })
		}
	}
}
