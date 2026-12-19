package hq.otium.pay

import emvcardsimulator.api.EmvCard

/** Computes 9F26 for one tap with the single-use key of that ATC; null when no key is held for it. */
fun interface CryptogramSigner {
	fun sign(atc: Int, input: ByteArray): ByteArray?
}

/**
 * The card side of an HCE tap, free of Android types so it runs in JVM tests. PaymentService forwards to it.
 */
class HceCard(private val card: EmvCard, private val signer: CryptogramSigner? = null) {
	private var pdol: List<Pair<String, Int>> = emptyList()

	fun process(apdu: ByteArray): ByteArray {
		val response = card.transmit(apdu)
		if (signer == null || !succeeded(response)) return response
		return when (apdu[0].toInt() and 0xFF to (apdu[1].toInt() and 0xFF)) {
			0x00 to 0xA4 -> response.also { remember(it) } // SELECT: its FCI carries the PDOL
			0x80 to 0xA8 -> withCryptogram(signer, apdu, response) // GPO
			else -> response
		}
	}

	private fun succeeded(response: ByteArray) = response.size >= 2 && response[response.size - 2] == 0x90.toByte() && response.last() == 0x00.toByte()

	private fun remember(fci: ByteArray) {
		val all = flatten(fci, 0, fci.size - 2)
		all.firstOrNull { it.tag == "9F38" }?.let { pdol = Tlv.dol(fci.copyOfRange(it.offset, it.offset + it.length)) }
	}

	/** otium-hmac: 9F26 = signer(ATC, 9F02 9F03 9F1A 95 5F2A 9A 9C 9F37 from the GPO's PDOL data, then 82 9F36 9F10). */
	private fun withCryptogram(signer: CryptogramSigner, gpo: ByteArray, response: ByteArray): ByteArray {
		val terminal = mutableMapOf<String, ByteArray>()
		var at = 7 // CLA INS P1 P2 Lc 83 L
		for ((tag, length) in pdol) terminal[tag] = gpo.copyOfRange(at, at + length).also { at += length }
		val card = flatten(response, 0, response.size - 2).associateBy { it.tag }
		fun value(tag: String) = card.getValue(tag).let { response.copyOfRange(it.offset, it.offset + it.length) }
		val input = TERMINAL_OBJECTS.map { terminal.getValue(it) } + CARD_OBJECTS.map { value(it) }
		val atc = value("9F36").fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
		val cryptogram = signer.sign(atc, input.fold(ByteArray(0), ByteArray::plus)) ?: return CONDITIONS_NOT_SATISFIED
		return response.copyOf().also { cryptogram.copyInto(it, card.getValue("9F26").offset) }
	}

	/** Items of the response template (6F or 77) and its nested templates, flattened. */
	private fun flatten(bytes: ByteArray, start: Int, end: Int): List<Tlv.Item> = Tlv.parse(bytes, start, end).flatMap {
		if (it.tag in TEMPLATES) listOf(it) + flatten(bytes, it.offset, it.offset + it.length) else listOf(it)
	}

	/** Reader left the field: returns the ATC to persist (null if no application was selected) and powers the card down. */
	fun deactivated(): Int? {
		// GET DATA 9F36 answers 9F 36 02 <ATC> 90 00 while the payment application is selected
		val response = card.transmit(GET_ATC)
		card.reset()
		val ok = response.size == 7 && response[5] == 0x90.toByte() && response[6] == 0x00.toByte()
		return if (ok) ((response[3].toInt() and 0xFF) shl 8) or (response[4].toInt() and 0xFF) else null
	}

	private companion object {
		val TEMPLATES = setOf("6F", "77", "A5", "BF0C")
		val TERMINAL_OBJECTS = listOf("9F02", "9F03", "9F1A", "95", "5F2A", "9A", "9C", "9F37")
		val CARD_OBJECTS = listOf("82", "9F36", "9F10")
		val CONDITIONS_NOT_SATISFIED = byteArrayOf(0x69, 0x85.toByte())
		val GET_ATC = byteArrayOf(0x80.toByte(), 0xCA.toByte(), 0x9F.toByte(), 0x36, 0x00)
	}
}
