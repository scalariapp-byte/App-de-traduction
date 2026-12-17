package com.scalari.traduction

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Bouton dans les réglages rapides (là où il y a Wi-Fi, lampe torche...).
 * Un appui : on coupe ou on rallume la traduction. Appui long : ouvre l'appli.
 */
class TuileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        majTuile()
    }

    override fun onClick() {
        super.onClick()
        Reglages.setActif(this, !Reglages.actif(this))
        // Utiliser la tuile vaut « ouverture » : la traduction peut tourner jusqu'au redémarrage.
        Reglages.marquerOuverture(this)
        majTuile()
    }

    private fun majTuile() {
        val tuile = qsTile ?: return
        val actif = Reglages.actif(this)
        tuile.state = if (actif) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tuile.label = "Traduction"
        tuile.subtitle = if (actif) "Activée" else "Coupée"
        tuile.icon = Icon.createWithResource(this, R.drawable.ic_translate)
        tuile.updateTile()
    }
}
