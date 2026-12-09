package hq.otium.pay

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Persists the issued card. MK_AC is sealed with a Keystore key.
 */
class WalletStore(private val prefs: SharedPreferences, private val box: SecretBox) {
	fun saveCard(card: CardData) {
		prefs.edit()
			.putString("card_pan", card.pan)
			.putString("card_psn", card.psn)
			.putString("card_expiry", card.expiry)
			.putString("card_profile", card.profile)
			.putString("card_mk_ac", box.seal(card.mkAc!!))
			.putInt("card_atc", 0) // a new card starts counting from zero
			.commit() // Reason: card setup runs under instrumentation, which kills the process before apply() reaches disk
	}

	/** Last ATC the card used; restored at personalisation so it never repeats. */
	fun atc(): Int = prefs.getInt("card_atc", 0)

	fun saveAtc(atc: Int) {
		prefs.edit().putInt("card_atc", atc).apply()
	}

	/** Stored card, or null. A card sealed under a key this install lacks is wiped: a reinstall gets a new card. */
	fun card(): CardData? {
		val pan = prefs.getString("card_pan", null) ?: return null
		val mkAc = try {
			box.open(prefs.getString("card_mk_ac", null)!!)
		} catch (foreign: GeneralSecurityException) {
			prefs.edit().clear().commit()
			return null
		}
		return CardData(pan, prefs.getString("card_psn", null)!!, prefs.getString("card_expiry", null)!!, prefs.getString("card_profile", null)!!, mkAc)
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
