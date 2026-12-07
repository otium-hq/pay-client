package hq.otium.pay

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class PayServer(val url: String, val token: String)

/**
 * Persists the issued card and the pay-server settings. MK_AC and the owner token are sealed with a Keystore key.
 */
class WalletStore(private val prefs: SharedPreferences, private val box: SecretBox) {
	fun saveServer(url: String, token: String) {
		prefs.edit().putString("server_url", url).putString("server_token", box.seal(token)).apply()
	}

	fun server(): PayServer? {
		val url = prefs.getString("server_url", null) ?: return null
		return PayServer(url, box.open(prefs.getString("server_token", null)!!))
	}

	fun saveCard(card: CardData) {
		prefs.edit()
			.putString("card_pan", card.pan)
			.putString("card_psn", card.psn)
			.putString("card_expiry", card.expiry)
			.putString("card_profile", card.profile)
			.putString("card_mk_ac", box.seal(card.mkAc))
			.putInt("card_atc", 0) // a new card starts counting from zero
			.apply()
	}

	/** Last ATC the card used; restored at personalisation so it never repeats. */
	fun atc(): Int = prefs.getInt("card_atc", 0)

	fun saveAtc(atc: Int) {
		prefs.edit().putInt("card_atc", atc).apply()
	}

	fun card(): CardData? {
		val pan = prefs.getString("card_pan", null) ?: return null
		return CardData(
			pan,
			prefs.getString("card_psn", null)!!,
			prefs.getString("card_expiry", null)!!,
			prefs.getString("card_profile", null)!!,
			box.open(prefs.getString("card_mk_ac", null)!!),
		)
	}

	companion object {
		private const val KEY_ALIAS = "otium-pay-wallet"

		fun open(context: Context): WalletStore =
			WalletStore(context.getSharedPreferences("wallet", Context.MODE_PRIVATE), SecretBox(keystoreKey()))

		/** AES key that never leaves Android Keystore; created on first use. */
		fun keystoreKey(): SecretKey {
			val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
			(keyStore.getKey(KEY_ALIAS, null) as SecretKey?)?.let { return it }
			val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
				.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
				.setKeySize(256)
				.build()
			return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
		}
	}
}
