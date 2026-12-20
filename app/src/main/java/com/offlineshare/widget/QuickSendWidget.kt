package com.offlineshare.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.offlineshare.R
import com.offlineshare.ui.ReceiveActivity
import com.offlineshare.ui.SendActivity

class QuickSendWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_send)
            val sendPi = PendingIntent.getActivity(
                context, 1,
                Intent(context, SendActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val recvPi = PendingIntent.getActivity(
                context, 2,
                Intent(context, ReceiveActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnWidgetSend, sendPi)
            views.setOnClickPendingIntent(R.id.btnWidgetReceive, recvPi)
            manager.updateAppWidget(id, views)
        }
    }
}
