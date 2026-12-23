package ava.music.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ava.music.App
import ava.music.playback.WidgetControlReceiver

/** Quick Settings tile: one tap toggles پژواک playback. */
class PezhvakTile : TileService() {

    override fun onClick() {
        sendBroadcast(
            android.content.Intent(this, WidgetControlReceiver::class.java)
                .setAction(WidgetControlReceiver.ACTION_TOGGLE)
        )
        refresh()
    }

    override fun onStartListening() { refresh() }

    private fun refresh() {
        val controller = (application as App).playerConnection.controller.value
        qsTile?.apply {
            state = if (controller?.isPlaying == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "پژواک"
            updateTile()
        }
    }
}