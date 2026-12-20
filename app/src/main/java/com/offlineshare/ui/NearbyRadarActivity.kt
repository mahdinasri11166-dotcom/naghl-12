package com.offlineshare.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.network.DiscoveredPeer
import com.offlineshare.network.LanScanner
import com.offlineshare.utils.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ShareIt-style nearby radar: continuous scan, 6-digit code connect, one-tap peer.
 */
class NearbyRadarActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private lateinit var tv: MaterialTextView
    private lateinit var spinner: CircularProgressIndicator
    private lateinit var etCode: TextInputEditText
    private var scanner: LanScanner? = null
    private var peers: List<DiscoveredPeer> = emptyList()
    private var pulseJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF0F4F8.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.radar_title)
            setBackgroundColor(0xFF00897B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })

        tv = MaterialTextView(this).apply {
            text = getString(R.string.radar_hint)
            setPadding(dp(16), dp(12), dp(16), dp(4))
            setTextColor(0xFF475569.toInt())
            textSize = 14f
        }
        root.addView(tv)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(8))
        }
        spinner = CircularProgressIndicator(this).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        }
        row.addView(spinner)
        row.addView(MaterialTextView(this).apply {
            text = getString(R.string.radar_scanning)
            setPadding(dp(12), 0, 0, 0)
            setTextColor(0xFF00897B.toInt())
            textSize = 13f
            tag = "scanLabel"
        })
        root.addView(row)

        // 6-digit code connect (ShareIt style)
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.radar_enter_code)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(4), dp(16), dp(4))
            }
        }
        etCode = TextInputEditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            maxLines = 1
        }
        til.addView(etCode)
        root.addView(til)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.radar_connect_code)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 0, dp(16), dp(4))
            }
            setOnClickListener { connectByCode() }
        })
        root.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.radar_rescan)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
            }
            setOnClickListener { startScan() }
        })

        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@NearbyRadarActivity)
            setPadding(dp(12), 0, dp(12), dp(16))
            clipToPadding = false
        }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        startScan()
        pulseJob = lifecycleScope.launch {
            while (isActive) {
                delay(2000)
                tv.text = getString(R.string.radar_found, peers.size)
            }
        }
    }

    private fun connectByCode() {
        val code = etCode.text?.toString()?.trim().orEmpty()
        if (code.length < 4) {
            Toast.makeText(this, R.string.radar_code_short, Toast.LENGTH_SHORT).show()
            return
        }
        val peer = scanner?.findByCode(code) ?: peers.firstOrNull { it.code == code }
        if (peer == null) {
            Toast.makeText(this, R.string.radar_code_not_found, Toast.LENGTH_LONG).show()
            AppLog.discovery("code $code not found among ${peers.size} peers")
            return
        }
        openPeer(peer)
    }

    private fun openPeer(peer: DiscoveredPeer) {
        val addr = "${peer.ip}:${peer.port}"
        AppLog.discovery("connect $addr ${peer.name}")
        startActivity(Intent(this, ReceiveActivity::class.java).apply {
            putExtra(ReceiveActivity.EXTRA_ADDRESS, addr)
        })
        Toast.makeText(this, getString(R.string.radar_connecting, peer.name.ifBlank { peer.ip }), Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun startScan() {
        scanner?.stop()
        tv.text = getString(R.string.radar_scanning)
        spinner.visibility = android.view.View.VISIBLE
        scanner = LanScanner { found ->
            runOnUiThread {
                peers = found.sortedByDescending { it.lastSeen }
                tv.text = getString(R.string.radar_found, found.size)
                spinner.visibility = if (found.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                list.adapter = PeerAdapter(peers) { openPeer(it) }
            }
        }
        scanner?.start()
    }

    override fun onDestroy() {
        pulseJob?.cancel()
        scanner?.stop()
        super.onDestroy()
    }

    private class PeerAdapter(
        private val items: List<DiscoveredPeer>,
        private val onClick: (DiscoveredPeer) -> Unit
    ) : RecyclerView.Adapter<PeerAdapter.VH>() {
        class VH(val card: MaterialCardView, val title: MaterialTextView, val sub: MaterialTextView) :
            RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val card = MaterialCardView(ctx).apply {
                radius = 16f * ctx.resources.displayMetrics.density
                cardElevation = 4f * ctx.resources.displayMetrics.density
                layoutParams = ViewGroup.MarginLayoutParams(MATCH, WRAP).apply {
                    setMargins(0, (6 * ctx.resources.displayMetrics.density).toInt(), 0, (6 * ctx.resources.displayMetrics.density).toInt())
                }
                setContentPadding(28, 28, 28, 28)
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val title = MaterialTextView(ctx).apply {
                textSize = 16f
                setTextColor(0xFF0F172A.toInt())
                paint.isFakeBoldText = true
            }
            val sub = MaterialTextView(ctx).apply {
                textSize = 12f
                setTextColor(0xFF64748B.toInt())
            }
            col.addView(title)
            col.addView(sub)
            card.addView(col)
            return VH(card, title, sub)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val p = items[pos]
            val age = ((System.currentTimeMillis() - p.lastSeen) / 1000).coerceAtLeast(0)
            h.title.text = p.name.ifBlank { p.ip }
            h.sub.text = buildString {
                append("${p.ip}:${p.port}")
                if (p.code.isNotBlank()) append("  ·  #${p.code}")
                append("  ·  ${age}s")
            }
            h.card.setOnClickListener { onClick(p) }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
