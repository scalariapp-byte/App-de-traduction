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
    private const val CLE_DEMARRAGE = "demarrage"
    private const val CLE_APPLIS = "applis"
    private const val CLE_BOOT_AUTORISE = "boot_autorise"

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

    /** Se lancer tout seul quand le téléphone démarre. */
    fun demarrage(c: Context) = prefs(c).getBoolean(CLE_DEMARRAGE, true)
    fun setDemarrage(c: Context, v: Boolean) = prefs(c).edit().putBoolean(CLE_DEMARRAGE, v).apply()

    private fun numeroDemarrage(c: Context): Int =
        android.provider.Settings.Global.getInt(
            c.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1
        )

    /** Appelé quand on ouvre l'appli : elle a le droit de fonctionner jusqu'au prochain redémarrage. */
    fun marquerOuverture(c: Context) =
        prefs(c).edit().putInt(CLE_BOOT_AUTORISE, numeroDemarrage(c)).apply()

    /**
     * Le service a-t-il le droit de travailler ? Oui si le lancement au démarrage est permis,
     * ou si l'appli a été ouverte depuis le dernier redémarrage du téléphone.
     */
    fun autorise(c: Context): Boolean =
        demarrage(c) || prefs(c).getInt(CLE_BOOT_AUTORISE, -2) == numeroDemarrage(c)

    /** Applications où la traduction est permise (jamais une appli sensible). */
    fun applis(c: Context): Set<String> =
        prefs(c).getStringSet(CLE_APPLIS, setOf("com.snapchat.android"))!!
            .filterNot { Sensibles.estSensible(it) }.toSet()

    fun ajouterAppli(c: Context, paquet: String) {
        if (Sensibles.estSensible(paquet)) return
        prefs(c).edit().putStringSet(CLE_APPLIS, applis(c) + paquet).apply()
    }

    fun retirerAppli(c: Context, paquet: String) =
        prefs(c).edit().putStringSet(CLE_APPLIS, applis(c) - paquet).apply()

    fun ecouter(c: Context, l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs(c).registerOnSharedPreferenceChangeListener(l)

    fun arreterEcoute(c: Context, l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs(c).unregisterOnSharedPreferenceChangeListener(l)

    const val CLE_APPLIS_PUBLIQUE = CLE_APPLIS

    /** Apparence de l'appli : 0 = comme le téléphone, 1 = clair, 2 = sombre. */
    fun theme(c: Context) = prefs(c).getInt("theme", 0)
    fun setTheme(c: Context, v: Int) = prefs(c).edit().putInt("theme", v).apply()

    /** 0 = traduction par-dessus les messages, 1 = seulement sur appui long. */
    fun mode(c: Context) = prefs(c).getInt("mode", 1)
    fun setMode(c: Context, v: Int) = prefs(c).edit().putInt("mode", v).apply()

    /** Vouvoiement pour une conversation (sinon on tutoie). */
    fun vouvoie(c: Context, conversation: String) =
        prefs(c).getBoolean("vous_" + conversation.lowercase(), false)
    fun setVouvoie(c: Context, conversation: String, v: Boolean) =
        prefs(c).edit().putBoolean("vous_" + conversation.lowercase(), v).apply()

    /** Langue dans laquelle traduire mes messages : "" = celle de la personne. */
    fun langueReponse(c: Context) = prefs(c).getString("langue_reponse", "")!!
    fun setLangueReponse(c: Context, code: String) = prefs(c).edit().putString("langue_reponse", code).apply()
}
