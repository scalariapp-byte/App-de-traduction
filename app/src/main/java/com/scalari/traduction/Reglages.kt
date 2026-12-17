package com.scalari.traduction

import android.content.Context

/** Réglages enregistrés sur le téléphone. */
object Reglages {
    private const val FICHIER = "reglages"
    private const val CLE_CONVERSATIONS = "conversations"
    private const val CLE_TOUTES = "toutes"
    private const val CLE_ACTIF = "actif"
    private const val CLE_SELECTION = "selection"
    private const val CLE_ECRIRE = "ecrire"
    private const val PREFIXE_LANGUE = "langue_"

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

    /** Mode « choisir une conversation directement dans Snapchat ». */
    fun selection(c: Context) = prefs(c).getBoolean(CLE_SELECTION, false)
    fun setSelection(c: Context, v: Boolean) = prefs(c).edit().putBoolean(CLE_SELECTION, v).apply()

    /** Bouton « traduire mon message » quand on écrit. */
    fun ecrire(c: Context) = prefs(c).getBoolean(CLE_ECRIRE, true)
    fun setEcrire(c: Context, v: Boolean) = prefs(c).edit().putBoolean(CLE_ECRIRE, v).apply()

    /** Dernière langue parlée par la personne, pour traduire mes réponses dans sa langue. */
    fun langue(c: Context, conversation: String): String? =
        prefs(c).getString(PREFIXE_LANGUE + conversation.lowercase(), null)

    fun setLangue(c: Context, conversation: String, code: String) =
        prefs(c).edit().putString(PREFIXE_LANGUE + conversation.lowercase(), code).apply()
}
