package hq.otium.pay

import emvcardsimulator.api.EmvCard
import hq.otium.pay.demo.DemoIssuer
import hq.otium.pay.demo.OtiumHmac
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Demo flavor only: one simulated tap with no reader and no network. An in-app terminal taps the phone's
 * real card code (CardPersonaliser + HceCard) and the TEST-ONLY DemoIssuer decides, as pay-server would.
 * Card keys are the issuer's per-ATC keys held raw in memory, single use, in place of the TEE.
 */
class DemoTap(private val issuer: DemoIssuer = DemoIssuer()) {
	/** code: ISO 8583 (0 approved, 5 do not honour, 57/61/62/65 TapPolicy); atc: the tap's counter. */
	class Result(val code: Int, val atc: Int)

	private var atc = 0
	private val spent = mutableSetOf<Int>()
	private val random = SecureRandom()
	private val card = issuer.card.let { CardData(it.pan, it.psn, it.expiry, "otium-hmac", null) }

	// Reason: like USAGE_COUNT_LIMIT 1, a key signs once
	private val signer = CryptogramSigner { atc, input ->
		if (!spent.add(atc)) null else OtiumHmac.cryptogram(issuer.atcKey(atc), listOf(input))
	}

	fun tap(amount: Long, now: Instant): Result {
		val hce = HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			CardPersonaliser.personalise(this, card, atc)
			reset()
		}, signer)
		val fci = hce.process(hex("00A4040007A000000003101000"))
		val pdol = Tlv.dol(value(fci, "9F38"))
		val terminal = terminalObjects(amount, now)
		val pdolData = pdol.map { (tag, length) -> terminal[tag] ?: ByteArray(length) }.fold(ByteArray(0), ByteArray::plus)
		val gpo = hce.process(hex("80A80000") + byteArrayOf((pdolData.size + 2).toByte(), 0x83.toByte(), pdolData.size.toByte()) + pdolData + 0)
		val tags = terminal + listOf("82", "9F36", "9F10", "9F26").associateWith { value(gpo, it) }
		atc = tags.getValue("9F36").fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
		return Result(issuer.authorise(tags, now), atc)
	}

	/** What a USD terminal puts in the PDOL: TTQ, amount, date, a fresh unpredictable number. */
	private fun terminalObjects(amount: Long, now: Instant): Map<String, ByteArray> = mapOf(
		"9F66" to "36004000", "9F02" to "%012d".format(amount), "9F03" to "000000000000", "9F1A" to "0840",
		"95" to "0000000000", "5F2A" to "0840", "9A" to DATE.format(now.atOffset(ZoneOffset.UTC)), "9C" to "00",
	).mapValues { hex(it.value) } + ("9F37" to ByteArray(4).also(random::nextBytes))

	/** Value of [tag] anywhere in a response, nested templates included (status word dropped). */
	private fun value(response: ByteArray, tag: String): ByteArray {
		fun find(start: Int, end: Int): ByteArray? = Tlv.parse(response, start, end).firstNotNullOfOrNull {
			when {
				it.tag == tag -> response.copyOfRange(it.offset, it.offset + it.length)
				it.tag in TEMPLATES -> find(it.offset, it.offset + it.length)
				else -> null
			}
		}
		return checkNotNull(find(0, response.size - 2)) { "no $tag in ${response.joinToString("") { "%02X".format(it) }}" }
	}

	private fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

	private companion object {
		val TEMPLATES = setOf("6F", "77", "A5", "BF0C")
		val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyMMdd")
	}
}
