package com.offlineshare.ui

import com.offlineshare.R

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * Queue adapter for selected files — tap shows name, long-press removes from queue.
 */
class SimpleUriAdapter(
    private val context: Context,
    private val onRemove: ((Uri) -> Unit)? = null
) : RecyclerView.Adapter<SimpleUriAdapter.VH>() {

    private val items = mutableListOf<Uri>()

    fun submit(list: List<Uri>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun currentItems(): List<Uri> = items.toList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val row = LinearLayout(parent.context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 20, 24, 20)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val text = TextView(parent.context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            textDirection = android.view.View.TEXT_DIRECTION_LOCALE
            textSize = 14f
            setTextColor(0xFF0F172A.toInt())
        }
        val badge = TextView(parent.context).apply {
            textSize = 11f
            setTextColor(0xFF64748B.toInt())
            setPadding(12, 0, 0, 0)
        }
        row.addView(text)
        row.addView(badge)
        return VH(row, text, badge)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val uri = items[position]
        val name = getName(uri) ?: uri.toString()
        holder.text.text = "${position + 1}. $name"
        holder.badge.text = context.getString(com.offlineshare.R.string.queue_long_press_remove)
        holder.itemView.setOnLongClickListener {
            onRemove?.invoke(uri)
            true
        }
    }

    override fun getItemCount() = items.size

    private fun getName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    class VH(
        row: LinearLayout,
        val text: TextView,
        val badge: TextView
    ) : RecyclerView.ViewHolder(row)
}
