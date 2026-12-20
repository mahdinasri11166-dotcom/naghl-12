package com.offlineshare.ui

import android.animation.ObjectAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.network.PairingCode
import com.offlineshare.network.TransferService
import com.offlineshare.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Premium LAN chat UI: bubbles, ticks, attachments, copy/edit, soft animations.
 */
class ChatActivity : BaseActivity() {

    private lateinit var bubbleHost: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var etMsg: EditText
    private lateinit var etHost: TextInputEditText
    private lateinit var etCode: TextInputEditText
    private lateinit var tvStatus: MaterialTextView
    private lateinit var statusDot: View
    private lateinit var btnSend: MaterialButton
    private lateinit var setupPanel: LinearLayout
    private var pollJob: Job? = null
    private var lastId = 0L
    private var hostAddress: String = ""
    private var sessionCode: String = ""
    private var sessionPin: String = ""
    private var myName: String = "Me"
    private val seenIds = HashSet<Long>()
    private val statusLabels = HashMap<Long, MaterialTextView>()
    private var lastPeerMsgId = 0L
    private var fullSyncCounter = 0
    private var editingId: Long? = null
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) sendAttachment(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        myName = Prefs.getDeviceName(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFE3F2FD.toInt(), 0xFFF5F7FB.toInt(), 0xFFECEFF1.toInt())
            )
        }

        // App bar
        val appBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF0277BD.toInt(), 0xFF0288D1.toInt(), 0xFF00ACC1.toInt())
            )
            elevation = dp(6).toFloat()
        }
        appBar.addView(MaterialToolbar(this).apply {
            title = getString(R.string.chat_title)
            setTitleTextColor(Color.WHITE)
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(Color.WHITE)
            setNavigationOnClickListener { finish() }
            setBackgroundColor(Color.TRANSPARENT)
        })
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), dp(12))
        }
        statusDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF90A4AE.toInt())
            }
        }
        statusRow.addView(statusDot)
        tvStatus = MaterialTextView(this).apply {
            text = getString(R.string.chat_status_idle)
            setTextColor(0xEEFFFFFF.toInt())
            textSize = 13f
        }
        statusRow.addView(tvStatus)
        appBar.addView(statusRow)
        root.addView(appBar)

        // Setup panel (collapsible after connect)
        setupPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(4))
        }
        setupPanel.addView(MaterialTextView(this).apply {
            text = getString(R.string.chat_hint_advanced)
            setTextColor(0xFF546E7A.toInt())
            textSize = 12f
            setPadding(0, 0, 0, dp(6))
        })
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.chat_host_hint)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        }
        etHost = TextInputEditText(this)
        til.addView(etHost)
        setupPanel.addView(til)
        val tilCode = TextInputLayout(this).apply {
            hint = getString(R.string.chat_code_hint)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) }
        }
        etCode = TextInputEditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        tilCode.addView(etCode)
        setupPanel.addView(tilCode)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
        }
        row.addView(gradientBtn(getString(R.string.chat_host), 0xFF0277BD.toInt()) { startHost() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) }
        })
        row.addView(gradientBtn(getString(R.string.chat_join), 0xFF00897B.toInt()) { joinGuest() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        })
        setupPanel.addView(row)
        root.addView(setupPanel)

        bubbleHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(bubbleHost)
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // Composer
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadii = floatArrayOf(dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), 0f, 0f, 0f, 0f)
            }
            elevation = dp(8).toFloat()
        }
        composer.addView(circleIconBtn("📎") {
            if (hostAddress.isBlank()) {
                Toast.makeText(this@ChatActivity, R.string.chat_status_idle, Toast.LENGTH_SHORT).show()
            } else pickFile.launch(arrayOf("*/*"))
        })
        etMsg = EditText(this).apply {
            hint = getString(R.string.chat_message_hint)
            maxLines = 5
            minLines = 1
            background = null
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setHintTextColor(0xFF90A4AE.toInt())
        }
        composer.addView(etMsg, LinearLayout.LayoutParams(0, WRAP, 1f))
        btnSend = MaterialButton(this).apply {
            text = "➤"
            textSize = 18f
            isEnabled = false
            setBackgroundColor(0xFF0277BD.toInt())
            setTextColor(Color.WHITE)
            cornerRadius = dp(24)
            minimumWidth = dp(48)
            setOnClickListener { sendMsg() }
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(48)).apply { marginStart = dp(4) }
        }
        composer.addView(btnSend)
        root.addView(composer)
        setContentView(root)

        intent.getStringExtra(EXTRA_ADDRESS)?.let {
            etHost.setText(it)
            hostAddress = it
            setConnected(true)
            startPolling()
        }
    }

    private fun setConnected(ok: Boolean) {
        btnSend.isEnabled = ok
        etMsg.isEnabled = ok
        val dot = statusDot.background as? GradientDrawable
        if (ok) {
            tvStatus.text = getString(R.string.chat_status_connected, hostAddress)
            dot?.setColor(0xFF69F0AE.toInt())
            setupPanel.animate().alpha(0.35f).setDuration(280).start()
            pulseDot()
        } else {
            tvStatus.text = getString(R.string.chat_status_idle)
            dot?.setColor(0xFF90A4AE.toInt())
            setupPanel.alpha = 1f
        }
    }

    private fun pulseDot() {
        ObjectAnimator.ofFloat(statusDot, View.ALPHA, 1f, 0.35f, 1f).apply {
            duration = 1200
            repeatCount = ObjectAnimator.INFINITE
            start()
        }
    }

    private fun startHost() {
        if (TransferService.isRunning) {
            hostAddress = TransferService.currentAddress.orEmpty()
            sessionCode = TransferService.currentCode.orEmpty()
            etHost.setText(hostAddress)
            if (sessionCode.isNotBlank()) etCode.setText(sessionCode)
            setConnected(hostAddress.isNotBlank())
            addSystemBubble(getString(R.string.chat_host_ready, hostAddress, sessionCode.ifBlank { "—" }))
            startPolling()
            return
        }
        val code = PairingCode.generate()
        sessionCode = code
        etCode.setText(code)
        val intent = Intent(this, TransferService::class.java).apply {
            action = TransferService.ACTION_START
            putExtra(TransferService.EXTRA_PORT, 8080)
            putExtra(TransferService.EXTRA_STRIP, false)
            putExtra(TransferService.EXTRA_CODE, code)
            putStringArrayListExtra(TransferService.EXTRA_URIS, arrayListOf())
        }
        ContextCompat.startForegroundService(this, intent)
        lifecycleScope.launch {
            delay(700)
            hostAddress = TransferService.currentAddress.orEmpty()
            etHost.setText(hostAddress)
            setConnected(hostAddress.isNotBlank())
            addSystemBubble(getString(R.string.chat_host_ready, hostAddress, code))
            startPolling()
        }
    }

    private fun joinGuest() {
        hostAddress = etHost.text?.toString()?.trim().orEmpty()
        sessionCode = etCode.text?.toString()?.trim().orEmpty()
        if (hostAddress.isEmpty()) {
            Toast.makeText(this, R.string.toast_enter_address, Toast.LENGTH_SHORT).show()
            return
        }
        setConnected(true)
        addSystemBubble(getString(R.string.chat_joined, hostAddress))
        startPolling()
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = lifecycleScope.launch {
            while (isActive && hostAddress.isNotBlank()) {
                try {
                    fullSyncCounter++
                    val useFull = fullSyncCounter % 8 == 0
                    val lines = withContext(Dispatchers.IO) {
                        fetchChat(hostAddress, if (useFull) 0L else lastId, full = useFull)
                    }
                    var maxPeer = lastPeerMsgId
                    for (line in lines) {
                        val p = line.split("|", limit = 8)
                        if (p.size < 8) continue
                        val id = p[0].toLongOrNull() ?: continue
                        val timeMs = p[1].toLongOrNull() ?: System.currentTimeMillis()
                        val from = p[2]
                        val kind = p[3]
                        val fileName = p[4]
                        val edited = p[5] == "1"
                        val status = p[6].toIntOrNull() ?: 0
                        val text = p[7]
                        if (id > lastId) lastId = id
                        if (from != myName && id > maxPeer) maxPeer = id
                        if (seenIds.add(id)) {
                            addBubble(id, from, text, timeMs, from == myName, kind, fileName, edited, status)
                        } else {
                            updateStatus(id, status)
                        }
                    }
                    if (maxPeer > lastPeerMsgId) {
                        lastPeerMsgId = maxPeer
                        withContext(Dispatchers.IO) {
                            postAck(hostAddress, maxPeer, myName, read = false, sessionCode, sessionPin)
                            postAck(hostAddress, maxPeer, myName, read = true, sessionCode, sessionPin)
                        }
                    }
                } catch (_: Exception) {
                }
                delay(800)
            }
        }
    }

    private fun sendMsg() {
        val text = etMsg.text?.toString()?.trim().orEmpty()
        if (text.isEmpty() || hostAddress.isBlank()) return
        val editId = editingId
        btnSend.isEnabled = false
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (editId != null) {
                        postEdit(hostAddress, editId, myName, text, sessionCode, sessionPin)
                    } else {
                        postChat(hostAddress, myName, text, sessionCode, sessionPin)
                    }
                }
                etMsg.setText("")
                if (editId != null) {
                    editingId = null
                    btnSend.text = "➤"
                    seenIds.clear()
                    lastId = 0L
                    bubbleHost.removeAllViews()
                    statusLabels.clear()
                    Toast.makeText(this@ChatActivity, R.string.chat_edited, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, e.message ?: "error", Toast.LENGTH_SHORT).show()
            } finally {
                btnSend.isEnabled = hostAddress.isNotBlank()
            }
        }
    }

    private fun sendAttachment(uri: Uri) {
        if (hostAddress.isBlank()) return
        lifecycleScope.launch {
            try {
                Toast.makeText(this@ChatActivity, R.string.chat_sending_file, Toast.LENGTH_SHORT).show()
                withContext(Dispatchers.IO) {
                    val name = queryName(uri) ?: "file.bin"
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("read fail")
                    if (bytes.size > 4_000_000) {
                        throw IllegalStateException(getString(R.string.chat_file_too_big))
                    }
                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    uploadChatFile(hostAddress, myName, name, b64, sessionCode, sessionPin)
                }
                Toast.makeText(this@ChatActivity, R.string.chat_file_sent, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, e.message ?: "error", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun addSystemBubble(text: String) {
        val chip = MaterialTextView(this).apply {
            this.text = text.trim()
            setTextColor(0xFF455A64.toInt())
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(0xCCFFFFFF.toInt())
                cornerRadius = dp(20).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(dp(24), dp(6), dp(24), dp(6))
            }
        }
        bubbleHost.addView(chip)
        animateIn(chip)
        scrollDown()
    }

    private fun addBubble(
        id: Long,
        from: String,
        text: String,
        timeMs: Long,
        mine: Boolean,
        kind: String,
        fileName: String,
        edited: Boolean,
        status: Int = 0
    ) {
        val card = MaterialCardView(this).apply {
            radius = dp(18).toFloat()
            cardElevation = 4f
            setCardBackgroundColor(if (mine) 0xFF0277BD.toInt() else Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.78f).toInt().coerceAtMost(dp(320)),
                WRAP
            ).apply {
                gravity = if (mine) Gravity.END else Gravity.START
                setMargins(dp(4), dp(5), dp(4), dp(5))
            }
            tag = id
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        if (!mine) {
            col.addView(MaterialTextView(this).apply {
                this.text = from
                setTextColor(0xFF00ACC1.toInt())
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
        }
        if (kind == "file") {
            col.addView(MaterialTextView(this).apply {
                this.text = "📎  $fileName"
                setTextColor(if (mine) Color.WHITE else 0xFF1565C0.toInt())
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
        }
        col.addView(MaterialTextView(this).apply {
            this.text = if (edited) "$text  ✎" else text
            setTextColor(if (mine) Color.WHITE else 0xFF0F172A.toInt())
            textSize = 15.5f
            setLineSpacing(0f, 1.15f)
        })
        val meta = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        meta.addView(MaterialTextView(this).apply {
            this.text = timeFmt.format(Date(if (timeMs > 0) timeMs else System.currentTimeMillis()))
            setTextColor(if (mine) 0xB3FFFFFF.toInt() else 0xFF90A4AE.toInt())
            textSize = 10f
        })
        if (mine) {
            val tick = MaterialTextView(this).apply {
                textSize = 13f
                setPadding(dp(6), 0, 0, 0)
                this.text = tickText(status)
                setTextColor(tickColor(status))
            }
            statusLabels[id] = tick
            meta.addView(tick)
        }
        col.addView(meta)
        card.addView(col)
        card.setOnLongClickListener {
            val items = mutableListOf(getString(R.string.chat_copy))
            if (mine && kind == "text") items.add(getString(R.string.chat_edit))
            if (kind == "file" && fileName.isNotBlank()) items.add(getString(R.string.chat_download))
            android.app.AlertDialog.Builder(this)
                .setItems(items.toTypedArray()) { _, which ->
                    when (items[which]) {
                        getString(R.string.chat_copy) -> {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("chat", text))
                            Toast.makeText(this, R.string.chat_copied, Toast.LENGTH_SHORT).show()
                        }
                        getString(R.string.chat_edit) -> {
                            editingId = id
                            etMsg.setText(text)
                            btnSend.text = "✎"
                        }
                        getString(R.string.chat_download) -> downloadChatFile(fileName)
                    }
                }
                .show()
            true
        }
        if (kind == "file" && fileName.isNotBlank()) {
            card.setOnClickListener { downloadChatFile(fileName) }
        }
        bubbleHost.addView(card)
        animateIn(card)
        scrollDown()
    }

    private fun animateIn(v: View) {
        v.alpha = 0f
        v.translationY = dp(12).toFloat()
        v.animate().alpha(1f).translationY(0f).setDuration(220).start()
    }

    private fun updateStatus(id: Long, status: Int) {
        statusLabels[id]?.let { tv ->
            tv.text = tickText(status)
            tv.setTextColor(tickColor(status))
        }
    }

    private fun tickText(status: Int): String = when {
        status >= 1 -> "✓✓"
        else -> "✓"
    }

    private fun tickColor(status: Int): Int = when {
        status >= 2 -> 0xFF81D4FA.toInt()
        status >= 1 -> 0xCCFFFFFF.toInt()
        else -> 0x99FFFFFF.toInt()
    }

    private fun downloadChatFile(fileName: String) {
        lifecycleScope.launch {
            try {
                val dest = withContext(Dispatchers.IO) {
                    val base = normalize(hostAddress)
                    val enc = URLEncoder.encode(fileName, "UTF-8")
                    val conn = (URL("$base/chat/file/$enc").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 60_000
                        if (sessionCode.isNotBlank()) setRequestProperty("X-Naghl-Code", sessionCode)
                        if (sessionPin.isNotBlank()) setRequestProperty("X-Naghl-Pin", sessionPin)
                    }
                    try {
                        if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                        val dir = File(cacheDir, "chat_dl").also { it.mkdirs() }
                        val out = File(dir, fileName)
                        conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
                        out
                    } finally {
                        conn.disconnect()
                    }
                }
                val uri = FileProvider.getUriForFile(this@ChatActivity, "${packageName}.fileprovider", dest)
                val open = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, contentResolver.getType(uri) ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    startActivity(open)
                } catch (_: Exception) {
                    Toast.makeText(this@ChatActivity, dest.absolutePath, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun scrollDown() {
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun fetchChat(address: String, since: Long, full: Boolean = false): List<String> {
        val base = normalize(address)
        val q = if (full) "$base/chat?since=0&full=1" else "$base/chat?since=$since"
        val conn = (URL(q).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            if (sessionCode.isNotBlank()) setRequestProperty("X-Naghl-Code", sessionCode)
            if (sessionPin.isNotBlank()) setRequestProperty("X-Naghl-Pin", sessionPin)
        }
        return try {
            if (conn.responseCode !in 200..299) emptyList()
            else conn.inputStream.bufferedReader().readLines().filter { it.isNotBlank() }
        } finally {
            conn.disconnect()
        }
    }

    private fun postChat(address: String, from: String, text: String, code: String, pin: String) {
        val base = normalize(address)
        val body = URLEncoder.encode(text, "UTF-8")
        val conn = (URL("$base/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("X-Naghl-From", from)
            if (code.isNotBlank()) setRequestProperty("X-Naghl-Code", code)
            if (pin.isNotBlank()) setRequestProperty("X-Naghl-Pin", pin)
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun postEdit(address: String, id: Long, from: String, text: String, code: String, pin: String) {
        val base = normalize(address)
        val body = URLEncoder.encode(text, "UTF-8")
        val conn = (URL("$base/chat/edit?id=$id").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("X-Naghl-From", from)
            if (code.isNotBlank()) setRequestProperty("X-Naghl-Code", code)
            if (pin.isNotBlank()) setRequestProperty("X-Naghl-Pin", pin)
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadChatFile(
        address: String,
        from: String,
        name: String,
        b64: String,
        code: String,
        pin: String
    ) {
        val base = normalize(address)
        val encName = URLEncoder.encode(name, "UTF-8")
        val body = "B64:$b64"
        val conn = (URL("$base/chat/upload?name=$encName").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Content-Type", "application/octet-stream")
            setRequestProperty("X-Naghl-From", from)
            if (code.isNotBlank()) setRequestProperty("X-Naghl-Code", code)
            if (pin.isNotBlank()) setRequestProperty("X-Naghl-Pin", pin)
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.ISO_8859_1)) }
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun postAck(
        address: String,
        upToId: Long,
        from: String,
        read: Boolean,
        code: String,
        pin: String
    ) {
        val base = normalize(address)
        val mode = if (read) "r" else "d"
        val conn = (URL("$base/chat/ack?id=$upToId&mode=$mode").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 3000
            readTimeout = 3000
            setRequestProperty("X-Naghl-From", from)
            if (code.isNotBlank()) setRequestProperty("X-Naghl-Code", code)
            if (pin.isNotBlank()) setRequestProperty("X-Naghl-Pin", pin)
        }
        try {
            conn.outputStream.use { it.write(ByteArray(0)) }
            conn.responseCode
        } catch (_: Exception) {
        } finally {
            try {
                conn.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) return c.getString(i)
        }
        return uri.lastPathSegment
    }

    private fun normalize(address: String): String {
        var a = address.trim()
        if (!a.startsWith("http")) a = "http://$a"
        return a.trimEnd('/')
    }

    override fun onDestroy() {
        pollJob?.cancel()
        super.onDestroy()
    }

    private fun gradientBtn(label: String, color: Int, onClick: () -> Unit) =
        MaterialButton(this).apply {
            text = label
            textSize = 13f
            setBackgroundColor(color)
            setTextColor(Color.WHITE)
            cornerRadius = dp(14)
            setOnClickListener { onClick() }
        }

    private fun circleIconBtn(label: String, onClick: () -> Unit) =
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            textSize = 16f
            minimumWidth = dp(44)
            minHeight = dp(44)
            insetTop = 0
            insetBottom = 0
            setOnClickListener { onClick() }
        }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_ADDRESS = "extra_address"
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
