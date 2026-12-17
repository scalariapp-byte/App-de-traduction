package com.scalari.traduction

/**
 * Applications que Traduction ne lira JAMAIS, même si on le lui demande :
 * banques, paiement, santé, administration, mots de passe, réglages du téléphone...
 * Vérifié à la fois dans la liste de choix et dans le service lui-même.
 */
object Sensibles {

    private val motsCles = listOf(
        // banque et paiement
        "bank", "banque", "banca", "banco", "bnp", "societegenerale", "sg.", "creditagricole",
        "credit", "lcl", "caisse", "cic", "labanquepostale", "boursorama", "fortuneo", "hellobank",
        "monabanq", "n26", "revolut", "qonto", "shine", "lydia", "sumeria", "paylib", "paypal",
        "pay", "wallet", "wero", "visa", "mastercard", "amex", "cb.", "carte", "finance",
        "trading", "bourse", "crypto", "binance", "coinbase", "kraken", "etoro", "trade",
        "klarna", "oney", "cofidis", "floa", "younited", "nickel", "orangebank", "ma-french-bank",
        "western", "wise", "transferwise", "moneygram", "lebanquier",
        // santé
        "doctolib", "ameli", "vitale", "mutuelle", "sante", "health", "medical", "pharma",
        "com.alan", "maiia", "qare", "livi", "mesdocteurs", "monsherpa",
        // administration et identité
        "impots", "gouv", "franceconnect", "identite", "laposte.idn", "lidentitenumerique",
        "caf", "pole-emploi", "franceTravail", "francetravail", "urssaf", "antai",
        // mots de passe et sécurité
        "password", "passwd", "authenticator", "authy", "1password", "bitwarden", "lastpass",
        "dashlane", "keepass", "keeper", "nordpass", "proton.pass", "otp", "2fa", "vault",
        // système
        "com.android.settings", "com.miui.securitycenter", "com.google.android.gms",
        "com.android.vending", "com.miui.securitycore", "com.android.systemui",
        "packageinstaller", "permissioncontroller", "com.scalari.traduction",
    )

    fun estSensible(paquet: String, nom: String = ""): Boolean {
        val p = paquet.lowercase()
        val n = nom.lowercase()
        return motsCles.any { m -> val mm = m.lowercase(); p.contains(mm) || (n.isNotEmpty() && n.contains(mm)) }
    }
}
