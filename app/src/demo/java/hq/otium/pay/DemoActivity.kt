package hq.otium.pay

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import hq.otium.pay.demo.DemoIssuer
import java.time.Instant
import java.util.concurrent.Executors

/**
 * Demo flavor's only screen: set up the TEST-ONLY card, then simulate taps and show the issuer's decision.
 * Framework views on DeviceDefault.DayNight, like MainActivity; the look follows the design loosely (card colours).
 */
class DemoActivity : Activity() {
	private val worker = Executors.newSingleThreadExecutor()
	private val content by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			fitsSystemWindows = true
			addView(banner())
			addView(content.apply { setPadding(dp(24), dp(16), dp(24), dp(24)) })
		})
		render()
	}

	override fun onDestroy() {
		worker.shutdown()
		super.onDestroy()
	}

	private fun render() {
		content.removeAllViews()
		val session = tap ?: return noCard()
		content.addView(card())
		content.addView(text(limitsLine(DemoIssuer.DEMO_LIMITS), 14f).apply { setPadding(0, dp(12), 0, dp(16)) })
		val amount = EditText(this).apply {
			hint = "Amount (USD)"
			setText("5.00")
			inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
		}
		val headline = text("", 34f).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); gravity = Gravity.CENTER }
		val reason = text("", 18f).apply { gravity = Gravity.CENTER }
		val detail = text("", 12f).apply { typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER }
		val button = Button(this).apply { text = "Simulate tap" }
		button.setOnClickListener {
			val cents = amount.text.toString().toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it >= 0 }
				?: return@setOnClickListener run { amount.error = "Enter an amount" }
			button.isEnabled = false
			headline.text = "Reading…"
			reason.text = ""
			detail.text = ""
			worker.execute {
				val result = session.tap(cents, Instant.now())
				runOnUiThread {
					val outcome = DemoOutcome.of(result.code)
					headline.text = outcome.headline
					reason.text = outcome.reason.orEmpty()
					detail.text = "ATC %04X · code %02d".format(result.atc, result.code)
					button.isEnabled = true
				}
			}
		}
		listOf(amount, button, headline, reason, detail).forEach(content::addView)
	}

	private fun noCard() {
		content.addView(text("No card set up", 24f).apply { typeface = Typeface.SERIF; setPadding(0, dp(48), 0, dp(8)) })
		content.addView(text("The demo card is issued on this phone by a built-in test issuer. Nothing leaves the phone.", 16f))
		content.addView(Button(this).apply {
			text = "Set up demo card"
			setOnClickListener { tap = DemoTap(); render() }
		})
	}

	/** Persistent, in the layout itself so no theme can hide it. */
	private fun banner(): View = text("DEMO · test keys, no real money", 14f).apply {
		setTextColor(Color.WHITE)
		setBackgroundColor(ACCENT)
		typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
		gravity = Gravity.CENTER
		setPadding(dp(16), dp(10), dp(16), dp(10))
	}

	/** The design's dark card: gold edge, OTIUM in serif, number and expiry in mono. */
	private fun card(): View = FrameLayout(this).apply {
		val card = DemoIssuer.TEST_ONLY_CARD
		background = GradientDrawable().apply { setColor(CARD); cornerRadius = dp(16).toFloat(); setStroke(dp(1), ACCENT) }
		layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(200))
		fun label(value: String, size: Float, face: Typeface, gravity: Int) = text(value, size).apply {
			typeface = face
			setTextColor(CARD_TEXT)
			layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, gravity).apply { setMargins(dp(24), dp(22), dp(24), dp(22)) }
		}
		addView(label("O T I U M", 20f, Typeface.SERIF, Gravity.TOP or Gravity.START))
		addView(label("•••• ${card.pan.takeLast(4)}", 18f, Typeface.MONOSPACE, Gravity.BOTTOM or Gravity.START))
		addView(label("VALID THRU\n${card.expiry.takeLast(2)}/${card.expiry.take(2)}", 13f, Typeface.MONOSPACE, Gravity.BOTTOM or Gravity.END).apply { gravity = Gravity.END })
	}

	private fun text(value: String, size: Float) = TextView(this).apply { text = value; textSize = size }

	private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

	companion object {
		private val ACCENT = Color.parseColor("#9A671D")
		private val CARD = Color.parseColor("#24201A")
		private val CARD_TEXT = Color.parseColor("#F3EDE1")

		/** The demo card and its issuer outlive the activity (rotation), not the process: a restart starts over. */
		private var tap: DemoTap? = null

		fun limitsLine(limits: DemoIssuer.Limits): String = listOfNotNull(
			limits.perTapMax?.let { "${usd(it)} per tap" },
			limits.dailyMax?.let { "${usd(it)} per 24 h" },
			limits.tapsPerHour?.let { "$it taps per hour" },
		).joinToString(" · ", prefix = "Limits: ")

		private fun usd(cents: Long) = "$%d.%02d".format(cents / 100, cents % 100)
	}
}
