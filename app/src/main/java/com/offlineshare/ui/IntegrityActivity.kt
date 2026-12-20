package com.offlineshare.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.IntegrityChain
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * View local integrity hash-chain (not a public blockchain).
 */
class IntegrityActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0F172A.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.integrity_title)
            setBackgroundColor(0xFF1E293B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        val tv = MaterialTextView(this).apply {
            setTextColor(0xFFCBD5E1.toInt())
            textSize = 12f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.integrity_verify)
            setOnClickListener {
                val err = IntegrityChain.verify(this@IntegrityActivity)
                Toast.makeText(
                    this@IntegrityActivity,
                    if (err == null) getString(R.string.integrity_ok) else err,
                    Toast.LENGTH_LONG
                ).show()
                render(tv)
            }
        })
        val scroll = ScrollView(this).apply { addView(tv) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        render(tv)
    }

    private fun render(tv: MaterialTextView) {
        val list = IntegrityChain.load(this)
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        if (list.isEmpty()) {
            tv.text = getString(R.string.integrity_empty)
            return
        }
        tv.text = buildString {
            appendLine(getString(R.string.integrity_intro))
            appendLine()
            list.takeLast(50).forEach { e ->
                appendLine("#${e.index} ${e.direction} ${fmt.format(Date(e.timeMs))}")
                appendLine("  ${e.name} (${e.size} B)")
                appendLine("  sha256: ${e.contentSha256.take(20)}…")
                appendLine("  entry:  ${e.entryHash.take(20)}…")
                appendLine()
            }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    }
}
