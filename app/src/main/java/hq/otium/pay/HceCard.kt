package hq.otium.pay

import emvcardsimulator.api.EmvCard

/**
 * The card side of an HCE tap, free of Android types so it runs in JVM tests. PaymentService forwards to it.
 */
class HceCard(private val card: EmvCard) {
	fun process(apdu: ByteArray): ByteArray = card.transmit(apdu)

	/** Reader left the field: returns the ATC to persist (null if no application was selected) and powers the card down. */
	fun deactivated(): Int? {
		// GET DATA 9F36 answers 9F 36 02 <ATC> 90 00 while the payment application is selected
		val response = card.transmit(GET_ATC)
		card.reset()
		val ok = response.size == 7 && response[5] == 0x90.toByte() && response[6] == 0x00.toByte()
		return if (ok) ((response[3].toInt() and 0xFF) shl 8) or (response[4].toInt() and 0xFF) else null
	}

	private companion object {
		val GET_ATC = byteArrayOf(0x80.toByte(), 0xCA.toByte(), 0x9F.toByte(), 0x36, 0x00)
	}
}
