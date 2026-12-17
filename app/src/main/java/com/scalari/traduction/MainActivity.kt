package com.scalari.traduction

import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Base() {

    private lateinit var badge: TextView
    private lateinit var sousTitreAcces: TextView
    private lateinit var carteApplis: LinearLayout
    private lateinit var carteConversations: LinearLayout

    private lateinit var defile: ScrollView
    private lateinit var pageConversations: LinearLayout
    private lateinit var pageApplis: LinearLayout
    private val onglets = ArrayList<Pair<ImageView, TextView>>()
    private var ongletActif = 0

    /** Messageries proposées en premier dans la liste. */
    private val messageries = listOf(
        "com.snapchat.android", "com.whatsapp", "com.instagram.android",
        "com.facebook.orca", "org.telegram.messenger", "com.discord",
        "com.zhiliaoapp.musically", "com.twitter.android", "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging", "com.facebook.katana", "com.reddit.frontpage"
    )

    private data class Appli(val paquet: String, val nom: String, val icone: Drawable?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ---------------- Onglet « Conversations »
        pageConversations = nouvellePage()
        pageConversations.addView(enTete("Conversations", avecBadge = true))

        pageConversations.addView(titreSection("Service"))
        val ligneAcces = ligne(R.drawable.ic_accessibility, bleu, "Autorisation de lecture",
            sousTitre = "", chevron = true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        sousTitreAcces = ligneAcces.findViewWithTag("sous")
        // Continuer à marcher appli fermée : pas de limite de batterie + démarrage auto (Xiaomi).
        val ligneFond = ligne(R.drawable.ic_power, vert, "Fonctionner appli fermée",
            sousTitre = "", chevron = true) { autoriserArrierePlan() }
        sousTitreFond = ligneFond.findViewWithTag("sous")
        val lignes = mutableListOf<View>(ligneAcces, ligneFond)
        if (Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")) {
            lignes += ligne(R.drawable.ic_refresh, orange, "Démarrage automatique",
                sousTitre = "À activer sur Xiaomi / Poco", chevron = true) { ouvrirDemarrageXiaomi() }
        }
        pageConversations.addView(carte(*lignes.toTypedArray()))

        // Le bouton principal, bien en vue.
        pageConversations.addView(boutonPrincipal(R.drawable.ic_add, "Choisir une conversation") {
            choisirConversation()
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(20) })

        pageConversations.addView(titreSection("Conversations traduites"))
        carteConversations = carteVide()
        pageConversations.addView(carteConversations)

        // ---------------- Onglet « Applications »
        pageApplis = nouvellePage()
        pageApplis.addView(enTete("Applications", avecBadge = false))
        pageApplis.addView(titreSection("Applications choisies"))
        carteApplis = carteVide()
        pageApplis.addView(carteApplis)

        // ---------------- Assemblage : contenu + barre d'onglets en bas
        val racine = FrameLayout(this).apply { setBackgroundColor(fond) }
        defile = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, 0, 0, dp(84))
        }
        racine.addView(defile, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        racine.addView(barreOnglets(), FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT,
            Gravity.BOTTOM))
        setContentView(racine)

        montrerOnglet(0, anime = false)
        animerEntree(pageConversations)
    }

    override fun onResume() {
        super.onResume()
        // Ouvrir l'appli l'autorise à fonctionner jusqu'au prochain redémarrage.
        Reglages.marquerOuverture(this)
        Reglages.setSelection(this, false)
        majBadge()
        dessinerApplis()
        dessinerConversations()
    }

    // ================================================================ onglets

    private fun barreOnglets(): View {
        val barre = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(10))
            background = GradientDrawable().apply {
                setColor(if (nuit) 0xF21C1C1E.toInt() else 0xF2F9F9F9.toInt())
            }
            elevation = dpf(8)
        }
        // Fin liseré en haut de la barre, comme sur Mac / iPhone.
        val cadre = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cadre.addView(separateur(), LinearLayout.LayoutParams(MATCH_PARENT, 1))
        cadre.addView(barre, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val items = listOf(R.drawable.ic_chat to "Conversations", R.drawable.ic_apps to "Applications")
        items.forEachIndexed { i, (icone, nom) ->
            val bouton = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(2))
                setOnClickListener { montrerOnglet(i, anime = true) }
            }
            effetAppui(bouton, 0.9f)
            val img = ImageView(this).apply { setImageResource(icone) }
            val txt = TextView(this).apply {
                text = nom
                textSize = 11f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
            }
            bouton.addView(img, LinearLayout.LayoutParams(dp(24), dp(24)))
            bouton.addView(txt)
            barre.addView(bouton, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            onglets += img to txt
        }
        return cadre
    }

    private fun montrerOnglet(i: Int, anime: Boolean) {
        val versLaDroite = i > ongletActif
        ongletActif = i
        onglets.forEachIndexed { j, (img, txt) ->
            val c = if (j == i) bleu else gris
            img.imageTintList = ColorStateList.valueOf(c)
            txt.setTextColor(c)
            if (j == i && anime) rebond(img)
        }
        val page = if (i == 0) pageConversations else pageApplis
        if (page.parent === defile) return
        defile.removeAllViews()
        defile.addView(page)
        defile.scrollTo(0, 0)
        if (anime) {
            page.alpha = 0f
            page.translationX = dpf(if (versLaDroite) 40 else -40)
            page.animate().alpha(1f).translationX(0f).setDuration(260)
                .setInterpolator(DecelerateInterpolator(1.5f)).start()
        }
    }

    // ================================================================ en-tête

    private fun enTete(titre: String, avecBadge: Boolean): View {
        val bloc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val rangee = FrameLayout(this)
        rangee.addView(grandTitre(titre),
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        rangee.addView(boutonIcone(R.drawable.ic_settings) { v ->
            v.animate().rotationBy(90f).setDuration(300).start()
            startActivity(Intent(this, ParametresActivity::class.java))
            overridePendingTransition(R.anim.entree_droite, R.anim.sortie_gauche)
        }, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.END or Gravity.CENTER_VERTICAL))
        bloc.addView(rangee, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(12)
        })

        if (avecBadge) {
            badge = TextView(this).apply {
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(12), dp(5), dp(12), dp(5))
                setOnClickListener { toucherBadge() }
            }
            effetAppui(badge, 0.92f)
            bloc.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                topMargin = dp(6); marginStart = dp(4)
            })
        }
        return bloc
    }

    /** Toucher la pastille d'état : on PROPOSE (jamais d'action directe, pour éviter les erreurs). */
    private fun toucherBadge() {
        if (!serviceActive()) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
        }
        val actif = Reglages.actif(this)
        confirmer(
            if (actif) "Mettre la traduction en pause ?" else "Réactiver la traduction ?",
            if (actif) "Plus rien ne sera traduit tant que vous ne la réactivez pas."
            else "Les conversations choisies seront de nouveau traduites.",
            if (actif) "Mettre en pause" else "Réactiver",
            destructif = actif
        ) {
            Reglages.setActif(this, !actif)
            majBadge()
            rebond(badge)
        }
    }

    private fun confirmer(titre: String, message: String, action: String,
                          destructif: Boolean, ok: () -> Unit) {
        val boite = AlertDialog.Builder(this)
            .setTitle(titre)
            .setMessage(message)
            .setNegativeButton("Annuler", null)
            .setPositiveButton(action) { _, _ -> ok() }
            .create()
        // Toucher à côté annule.
        boite.setCanceledOnTouchOutside(true)
        boite.window?.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dpf(18); setColor(carte)
        })
        boite.setOnShowListener {
            boite.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(if (destructif) rouge else bleu)
            boite.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(bleu)
        }
        boite.show()
    }

    /** Pastille ronde avec les initiales et une couleur propre à chaque personne. */
    private fun avatar(nom: String): View {
        val couleurs = intArrayOf(0xFFFF9500.toInt(), 0xFF34C759.toInt(), 0xFF007AFF.toInt(),
            0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFF5856D6.toInt(), 0xFF30B0C7.toInt(),
            0xFFFFCC00.toInt())
        val initiales = nom.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
        return TextView(this).apply {
            text = initiales
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(couleurs[Math.floorMod(nom.lowercase().hashCode(), couleurs.size)])
            }
        }
    }

    private var sousTitreFond: TextView? = null

    private fun sansLimiteBatterie() =
        (getSystemService(POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(packageName)

    @android.annotation.SuppressLint("BatteryLife")
    private fun autoriserArrierePlan() {
        if (sansLimiteBatterie()) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
            return
        }
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:$packageName")))
        }
    }

    /** Écran Xiaomi « Démarrage automatique » (sinon, les infos de l'appli). */
    private fun ouvrirDemarrageXiaomi() {
        val xiaomi = Intent().setComponent(android.content.ComponentName("com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        runCatching { startActivity(xiaomi) }.onFailure {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }
    }

    private fun majBadge() {
        val acces = serviceActive()
        val enMarche = acces && Reglages.actif(this)
        val (texte, couleur) = when {
            !acces -> "●  Autorisation à donner  ›" to orange
            !enMarche -> "●  En pause  ›" to grisTuile
            else -> "●  Active  ›" to vert
        }
        badge.text = texte
        badge.setTextColor(couleur)
        badge.background = GradientDrawable().apply {
            cornerRadius = dpf(14)
            setColor(Color.argb(38, Color.red(couleur), Color.green(couleur), Color.blue(couleur)))
        }
        if (!::sousTitreAcces.isInitialized) return
        sousTitreFond?.let {
            val ok = sansLimiteBatterie()
            it.text = if (ok) "Autorisé" else "À autoriser"
            it.setTextColor(if (ok) vert else orange)
        }
        sousTitreAcces.text = if (acces) "Accordée" else "À accorder"
        sousTitreAcces.setTextColor(if (acces) vert else orange)
    }

    // ================================================================ applications

    private fun infosAppli(paquet: String): Appli? = runCatching {
        val ai = packageManager.getApplicationInfo(paquet, 0)
        Appli(paquet, packageManager.getApplicationLabel(ai).toString(), packageManager.getApplicationIcon(ai))
    }.getOrNull()

    private fun dessinerApplis() {
        val lignes = ArrayList<View>()
        for (p in Reglages.applis(this)) {
            val a = infosAppli(p) ?: continue
            val rangee = ligneAppli(a.icone, a.nom, sousTitre = "Appui long pour retirer")
            rangee.setOnLongClickListener {
                confirmer("Retirer ${a.nom} ?", "Ses conversations ne seront plus traduites.",
                    "Retirer", destructif = true) {
                    Reglages.retirerAppli(this, p)
                    dessinerApplis()
                }
                true
            }
            effetAppui(rangee, 0.98f)
            lignes += rangee
        }
        lignes += ligne(R.drawable.ic_add, bleu, "Ajouter une application",
            couleurTitre = bleu) { choisirAppli() }
        remplirCarte(carteApplis, lignes)
    }

    private fun applisInstallees(): List<Appli> {
        val intention = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val dejaLa = Reglages.applis(this)
        return packageManager.queryIntentActivities(intention, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it !in dejaLa }
            .mapNotNull { infosAppli(it) }
            .filterNot { Sensibles.estSensible(it.paquet, it.nom) }
            .sortedWith(compareBy(
                { val i = messageries.indexOf(it.paquet); if (i < 0) Int.MAX_VALUE else i },
                { it.nom.lowercase() }))
    }

    private fun choisirAppli() {
        val liste = applisInstallees()
        val corps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val boite = AlertDialog.Builder(this)
            .setTitle("Ajouter une application")
            .setView(corps)
            .setNegativeButton("Fermer", null)
            .create()

        // Barre de recherche, façon Spotlight.
        val recherche = EditText(this).apply {
            hint = "Rechercher"
            textSize = 16f
            setTextColor(encre)
            setHintTextColor(gris)
            isSingleLine = true
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dpf(12)
                setColor(if (nuit) 0xFF2C2C2E.toInt() else 0xFFEEEEF0.toInt())
            }
        }
        corps.addView(recherche, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(20), dp(4), dp(20), dp(8))
        })

        val contenu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lignes = liste.map { a ->
            a to ligneAppli(a.icone, a.nom) {
                Reglages.ajouterAppli(this, a.paquet)
                boite.dismiss()
                dessinerApplis()
            }
        }
        lignes.forEach { (_, v) -> contenu.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        val vide = TextView(this).apply {
            text = "Aucune application trouvée"
            textSize = 14f
            setTextColor(gris)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(24))
            visibility = View.GONE
        }
        contenu.addView(vide)
        contenu.addView(TextView(this).apply {
            text = "Les applis de banque, paiement, santé, administration et mots de passe ne sont jamais proposées."
            textSize = 12f
            setTextColor(gris)
            setPadding(dp(20), dp(10), dp(20), dp(4))
        })
        corps.addView(ScrollView(this).apply { addView(contenu) },
            LinearLayout.LayoutParams(MATCH_PARENT, dp(420)))

        recherche.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                var n = 0
                lignes.forEach { (a, v) ->
                    val ok = q.isEmpty() || a.nom.lowercase().contains(q)
                    v.visibility = if (ok) View.VISIBLE else View.GONE
                    if (ok) n++
                }
                vide.visibility = if (n == 0) View.VISIBLE else View.GONE
            }
        })

        boite.window?.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dpf(18); setColor(carte)
        })
        boite.show()
    }

    // ================================================================ conversations

    private fun choisirTuVous(nom: String) {
        val boite = AlertDialog.Builder(this)
            .setTitle(nom)
            .setSingleChoiceItems(arrayOf("Elle me tutoie (tu)", "Elle me vouvoie (vous)"),
                if (Reglages.vouvoie(this, nom)) 1 else 0) { d, i ->
                Reglages.setVouvoie(this, nom, i == 1)
                d.dismiss()
                dessinerConversations()
            }
            .setNegativeButton("Annuler", null)
            .create()
        boite.setCanceledOnTouchOutside(true)
        boite.window?.setBackgroundDrawable(GradientDrawable().apply { cornerRadius = dpf(18); setColor(carte) })
        boite.show()
    }

    private fun dessinerConversations() {
        val lignes = ArrayList<View>()
        val noms = Reglages.conversations(this).sortedBy { it.lowercase() }
        for (nom in noms) {
            val vous = Reglages.vouvoie(this, nom)
            val rangee = ligne(R.drawable.ic_person, grisTuile, nom,
                sousTitre = if (vous) "Vouvoiement · appui long pour retirer" else "Tutoiement · appui long pour retirer") {
                choisirTuVous(nom)
            }
            // Remplace la tuile par l'avatar de la personne.
            val tuile = rangee.getChildAt(0) as FrameLayout
            tuile.background = null
            tuile.removeAllViews()
            tuile.addView(avatar(nom), FrameLayout.LayoutParams(dp(30), dp(30)))
            rangee.setOnLongClickListener {
                confirmer("Retirer « $nom » ?", "Cette conversation ne sera plus traduite.",
                    "Retirer", destructif = true) {
                    Reglages.retirerConversation(this, nom)
                    dessinerConversations()
                }
                true
            }
            effetAppui(rangee, 0.98f)
            lignes += rangee
        }
        if (noms.isEmpty()) {
            lignes += ligne(R.drawable.ic_chat, grisTuile,
                if (Reglages.toutes(this)) "Toutes les conversations sont traduites" else "Aucune pour l'instant",
                couleurTitre = gris)
        }
        remplirCarte(carteConversations, lignes)
    }

    private fun choisirConversation() {
        if (!serviceActive()) {
            Toast.makeText(this, "Accordez d'abord l'autorisation de lecture", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val applis = Reglages.applis(this).mapNotNull { infosAppli(it) }
        when (applis.size) {
            0 -> {
                Toast.makeText(this, "Ajoutez d'abord une application", Toast.LENGTH_SHORT).show()
                montrerOnglet(1, anime = true)
            }
            1 -> ouvrirPourChoisir(applis[0].paquet)
            else -> {
                val contenu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val boite = AlertDialog.Builder(this)
                    .setTitle("Dans quelle application ?")
                    .setView(contenu)
                    .setNegativeButton("Annuler", null)
                    .create()
                for (a in applis) {
                    contenu.addView(ligneAppli(a.icone, a.nom) {
                        boite.dismiss(); ouvrirPourChoisir(a.paquet)
                    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                }
                boite.window?.setBackgroundDrawable(GradientDrawable().apply {
                    cornerRadius = dpf(18); setColor(carte)
                })
                boite.show()
            }
        }
    }

    private fun ouvrirPourChoisir(paquet: String) {
        val lancer = packageManager.getLaunchIntentForPackage(paquet) ?: return
        startActivity(lancer)
        // Activé après le départ, sinon onResume l'annulerait.
        window.decorView.postDelayed({ Reglages.setSelection(this, true) }, 300)
    }
}
