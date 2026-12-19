package hq.otium.pay.demo

import org.json.JSONObject

/** The shared vector files pay-server exports, read from the test classpath. */
object Vectors {
	fun load(name: String): JSONObject = JSONObject(Vectors::class.java.getResource("/$name")!!.readText())

	fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

	fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
}
