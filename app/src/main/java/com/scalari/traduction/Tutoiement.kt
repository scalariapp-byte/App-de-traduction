package com.scalari.traduction

/**
 * Le traducteur hors ligne de Google traduit souvent « you » par « vous ».
 * Entre amis, on se tutoie : on transforme les tournures les plus courantes.
 */
object Tutoiement {

    private const val L = "a-zàâäéèêëîïôöùûüç"

    /** Verbes irréguliers : forme « vous » → forme « tu ». */
    private val irreguliers = mapOf(
        "êtes" to "es", "avez" to "as", "allez" to "vas", "faites" to "fais", "dites" to "dis",
        "pouvez" to "peux", "voulez" to "veux", "savez" to "sais", "voyez" to "vois",
        "venez" to "viens", "devez" to "dois", "prenez" to "prends", "comprenez" to "comprends",
        "apprenez" to "apprends", "mettez" to "mets", "croyez" to "crois", "connaissez" to "connais",
        "sortez" to "sors", "partez" to "pars", "dormez" to "dors", "sentez" to "sens",
        "écrivez" to "écris", "lisez" to "lis", "attendez" to "attends", "entendez" to "entends",
        "répondez" to "réponds", "vendez" to "vends", "perdez" to "perds", "buvez" to "bois",
        "recevez" to "reçois", "tenez" to "tiens", "revenez" to "reviens", "devenez" to "deviens",
        "finissez" to "finis", "choisissez" to "choisis", "réussissez" to "réussis",
        "vivez" to "vis", "suivez" to "suis", "ouvrez" to "ouvres", "offrez" to "offres",
        "étiez" to "étais", "aviez" to "avais", "serez" to "seras", "aurez" to "auras",
        "irez" to "iras", "ferez" to "feras", "pourrez" to "pourras", "voudrez" to "voudras",
        "seriez" to "serais", "auriez" to "aurais", "pourriez" to "pourrais", "voudriez" to "voudrais",
        "devriez" to "devrais", "feriez" to "ferais", "sauriez" to "saurais", "aimeriez" to "aimerais",
        "soyez" to "sois", "ayez" to "aies",
    )

    /** Forme « vous » d'un verbe → forme « tu ». */
    private fun conjuguer(v: String): String {
        val bas = v.lowercase()
        irreguliers[bas]?.let { return garderMajuscule(v, it) }
        val r = when {
            bas.endsWith("iez") -> bas.dropLast(3) + "ais"    // imparfait / conditionnel
            bas.endsWith("rez") -> bas.dropLast(2) + "as"     // futur
            bas.endsWith("ez") -> bas.dropLast(2) + "es"      // présent des verbes en -er
            else -> bas
        }
        return garderMajuscule(v, r)
    }

    private fun garderMajuscule(modele: String, mot: String) =
        if (modele.firstOrNull()?.isUpperCase() == true) mot.replaceFirstChar { it.uppercase() } else mot

    private fun voyelle(mot: String) = mot.firstOrNull()?.lowercaseChar()?.let { it in "aàâeéèêiîoôuûhy" } == true

    /** Genre deviné d'après la fin du nom (votre → ton / ta). */
    private fun possessif(nom: String, maj: Boolean): String {
        val n = nom.lowercase()
        val feminin = listOf("tion", "sion", "té", "ure", "ance", "ence", "ie", "ée", "ette",
            "elle", "ise", "ine", "ade", "vidéo", "photo", "mère", "soeur", "sœur", "copine",
            "amie", "famille", "maison", "voiture", "chambre", "vie", "journée", "soirée", "idée")
            .any { n.endsWith(it) }
        val mot = if (voyelle(nom) || !feminin) "ton" else "ta"
        return if (maj) mot.replaceFirstChar { it.uppercase() } else mot
    }

    /** La personne vouvoie-t-elle dans sa langue (Sie, usted, Lei, você…) ? */
    fun formelDansOriginal(original: String): Boolean {
        val o = " $original "
        return Regex("\\s(usted|ustedes|vous|vossa|o senhor|a senhora)\\b", RegexOption.IGNORE_CASE).containsMatchIn(o) ||
            Regex("[a-zäöüß,]\\s(Sie|Ihnen|Ihr|Ihre|Lei|Vi)\\b").containsMatchIn(o)
    }

    fun appliquer(texte: String): String {
        if (!texte.contains("vous", true) && !texte.contains("votre", true) &&
            !texte.contains("vos", true)) return texte
        var s = texte

        // Expressions toutes faites.
        s = s.replace(Regex("s'il vous plaît", RegexOption.IGNORE_CASE)) { garderMajuscule(it.value, "s'il te plaît") }
        s = s.replace(Regex("(?i)\\bvous-même\\b")) { garderMajuscule(it.value, "toi-même") }

        // Inversion : « avez-vous » → « as-tu », « qu'avez-vous » → « qu'as-tu ».
        s = s.replace(Regex("(?i)\\b([$L]+)-vous\\b")) { conjuguer(it.groupValues[1]) + "-tu" }

        // Sujet : « vous avez » → « tu as ».
        s = s.replace(Regex("(?i)\\bvous ((?:ne |n'|les |le |la |l'|leur |lui |me |m'|en |y )*)([$L]+(?:ez|iez)|êtes|faites|dites)\\b")) { m ->
            garderMajuscule(m.value, "tu ") + m.groupValues[1] + conjuguer(m.groupValues[2])
        }

        // Complément après un autre sujet : « je vous aime » → « je t'aime », « il vous dit » → « il te dit ».
        s = s.replace(Regex("(?i)\\b(je|j'|il|elle|on|ils|elles|nous|ça|cela|qui|ne|n') ?vous ([$L]+)")) { m ->
            val sujet = m.groupValues[1]
            val verbe = m.groupValues[2]
            val espace = if (sujet.endsWith("'")) "" else " "
            sujet + espace + (if (voyelle(verbe)) "t'" else "te ") + verbe
        }

        // Après une préposition : « pour vous » → « pour toi ».
        s = s.replace(Regex("(?i)\\b(pour|avec|chez|sans|à|de|que|comme|et|ou|sur|vers|entre) vous\\b")) {
            it.groupValues[1] + " toi"
        }

        // Possessifs.
        s = s.replace(Regex("(?i)\\bvotre ([$L]+)")) { m ->
            possessif(m.groupValues[1], m.value.first().isUpperCase()) + " " + m.groupValues[1]
        }
        s = s.replace(Regex("(?i)\\bvos\\b")) { garderMajuscule(it.value, "tes") }
        s = s.replace(Regex("(?i)\\b(le|la|les) vôtres?\\b")) { m ->
            val art = m.groupValues[1].lowercase()
            garderMajuscule(m.value, when (art) { "la" -> "la tienne"; "les" -> "les tiens"; else -> "le tien" })
        }

        // Ce qui reste : « vous » seul devient « tu » (le plus souvent sujet).
        s = s.replace(Regex("(?i)\\bvous\\b")) { garderMajuscule(it.value, "tu") }
        return s
    }
}
