package com.offlineshare.tile

import android.content.Intent
import android.service.quicksettings.TileService
import com.offlineshare.ui.SendActivity

class SendTileService : TileService() {
    override fun onClick() {
        val i = Intent(this, SendActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivityAndCollapse(i)
    }
}
