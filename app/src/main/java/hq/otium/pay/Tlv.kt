package hq.otium.pay

/** Minimal BER-TLV reader for EMV responses: 1-3 byte tags, 1-3 byte lengths. */
object Tlv {
	data class Item(val tag: String, val offset: Int, val length: Int)

	fun parse(bytes: ByteArray, start: Int = 0, end: Int = bytes.size): List<Item> {
		val items = mutableListOf<Item>()
		var i = start
		while (i < end) {
			val tagStart = i
			// Reason: low five bits all set means the tag continues; each further byte continues while bit 8 is set
			if (bytes[i++].toInt() and 0x1F == 0x1F) while (bytes[i++].toInt() and 0x80 != 0) Unit
			val tag = bytes.copyOfRange(tagStart, i).joinToString("") { "%02X".format(it) }
			var length = bytes[i++].toInt() and 0xFF
			if (length > 0x80) length = (0 until length - 0x80).fold(0) { acc, _ -> (acc shl 8) or (bytes[i++].toInt() and 0xFF) }
			items += Item(tag, i, length)
			i += length
		}
		return items
	}

	/** Data object list (e.g. PDOL 9F38): tag and length pairs, no values. */
	fun dol(bytes: ByteArray): List<Pair<String, Int>> {
		val entries = mutableListOf<Pair<String, Int>>()
		var i = 0
		while (i < bytes.size) {
			val tagStart = i
			if (bytes[i++].toInt() and 0x1F == 0x1F) while (bytes[i++].toInt() and 0x80 != 0) Unit
			entries += bytes.copyOfRange(tagStart, i).joinToString("") { "%02X".format(it) } to (bytes[i++].toInt() and 0xFF)
		}
		return entries
	}
}
