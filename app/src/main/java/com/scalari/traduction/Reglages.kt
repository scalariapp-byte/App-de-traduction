package com.scalari.traduction

import android.content.Context

/** Réglages enregistrés sur le téléphone. */
object Reglages {
    private const val FICHIER = "reglages"
    private const val CLE_CONVERSATIONS = "conversations"
    private const val CLE_TOUTES = "toutes"
    private const val CLE_ACTIF = "actif"

    private fun prefs(c: Context) = c.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    fun conversations(c: Context): Set<String> =
        prefs(c).getStringSet(CLE_CONVERSATIONS, emptySet())!!.toSet()

    fun ajouterConversation(c: Context, nom: String) {
        val n = nom.trim()
        if (n.isEmpty()) return
        prefs(c).edit().putStringSet(CLE_CONVERSATIONS, conversations(c) + n).apply()
    }

    fun retirerConversation(c: Context, nom: String) {
        prefs(c).edit().putStringSet(CLE_CONVERSATIONS, conversations(c) - nom).apply()
    }

    fun toutes(c: Context) = prefs(c).getBoolean(CLE_TOUTES, false)
    fun setToutes(c: Context, v: Boolean) = prefs(c).edit().putBoolean(CLE_TOUTES, v).apply()

    fun actif(c: Context) = prefs(c).getBoolean(CLE_ACTIF, true)
    fun setActif(c: Context, v: Boolean) = prefs(c).edit().putBoolean(CLE_ACTIF, v).apply()
}
