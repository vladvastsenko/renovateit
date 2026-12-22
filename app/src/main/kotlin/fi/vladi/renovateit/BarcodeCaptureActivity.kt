package fi.vladi.renovateit

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.ScanOptions

private const val EXTRA_BACK_LABEL = "fi.vladi.renovateit.SCANNER_BACK_LABEL"

/** Use the same scanner and cancellation contract from every app entry point.
 * The label comes from the user's selected in-app locale, not the device locale. */
internal fun renovateScanOptions(prompt: String, backLabel: String) = ScanOptions().apply {
    setCaptureActivity(BarcodeCaptureActivity::class.java)
    setDesiredBarcodeFormats(ScanOptions.ONE_D_CODE_TYPES)
    setPrompt(prompt)
    setBeepEnabled(false)
    setOrientationLocked(false)
    addExtra(EXTRA_BACK_LABEL, backLabel)
}

/** The scanner owns its own safe-area layout. The single-scan decoding and
 * camera lifecycle are still handled by JourneyApps CaptureActivity. */
class BarcodeCaptureActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        val preview = DecoratedBarcodeView(this)
        root.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val back = Button(this).apply {
            text = intent.getStringExtra(EXTRA_BACK_LABEL)
                ?.takeIf { it.isNotBlank() } ?: getString(R.string.back)
            isAllCaps = false
            gravity = Gravity.CENTER
            minHeight = dp(56)
            minimumHeight = dp(56)
            setOnClickListener {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }
        val backParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(12), dp(6), dp(12), dp(6)) }
        root.addView(back, backParams)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        return preview
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
