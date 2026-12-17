package com.scalari.traduction

import android.animation.LayoutTransition
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {

    companion object {
        private const val DEPOT = "https://github.com/scalariapp-byte/App-de-traduction"
        private const val APK = "$DEPOT/raw/apk/Traduction-Snap.apk"
        private const val VERSION_EN_LIGNE =
            "https://raw.githubusercontent.com/scalariapp-byte/App-de-traduction/apk/VERSION.txt"
    }

    // ---------------------------------------------------------------- couleurs

    private var nuit = false
    private val fond get() = if (nuit) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    private val carte get() = if (nuit) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
    private val encre get() = if (nuit) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    private val gris get() = if (nuit) 0xFF8E8E93.toInt() else 0xFF6C6C70.toInt()
    private val trait get() = if (nuit) 0xFF38383A.toInt() else 0xFFE0E0E5.toInt()
    private val appui get() = if (nuit) 0x22FFFFFF else 0x14000000
    private val bleu get() = if (nuit) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
    private val vert get() = if (nuit) 0xFF30D158.toInt() else 0xFF34C759.toInt()
    private val rouge get() = if (nuit) 0xFFFF453A.toInt() else 0xFFFF3B30.toInt()
    private val orange = 0xFFFF9500.toInt()
    private val violet = 0xFFAF52DE.toInt()
    private val indigo = 0xFF5856D6.toInt()
    private val turquoise = 0xFF30B0C7.toInt()
    private val grisTuile = 0xFF8E8E93.toInt()
    private val noir = 0xFF333336.toInt()

    // ---------------------------------------------------------------- état

    private lateinit var badge: TextView
    private lateinit var sousTitreAcces: TextView
    private lateinit var carteConversations: LinearLayout
    private lateinit var carteLangues: LinearLayout
    private lateinit var sousTitreMaj: TextView
    private lateinit var iconeMaj: ImageView
    private var majDisponible = false
    private var saisieOuverte = false

    private val gestionnaire by lazy { RemoteModelManager.getInstance() }
    private val enTelechargement = HashSet<String>()

    private val langues = listOf(
        TranslateLanguage.ENGLISH to "Anglais",
        TranslateLanguage.SPANISH to "Espagnol",
        TranslateLanguage.PORTUGUESE to "Portugais",
        TranslateLanguage.ITALIAN to "Italien",
        TranslateLanguage.GERMAN to "Allemand",
        TranslateLanguage.DUTCH to "Néerlandais",
        TranslateLanguage.ARABIC to "Arabe",
        TranslateLanguage.TURKISH to "Turc",
        TranslateLanguage.RUSSIAN to "Russe",
        TranslateLanguage.UKRAINIAN to "Ukrainien",
        TranslateLanguage.POLISH to "Polonais",
        TranslateLanguage.ROMANIAN to "Roumain",
        TranslateLanguage.CHINESE to "Chinois",
        TranslateLanguage.JAPANESE to "Japonais",
        TranslateLanguage.KOREAN to "Coréen",
        TranslateLanguage.HINDI to "Hindi",
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Int) = v * resources.displayMetrics.density

    // ================================================================ écran

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nuit = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        window.statusBarColor = fond
        window.navigationBarColor = fond
        if (!nuit) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(40))
        }

        // ---- En-tête
        page.addView(enTete())

        // ---- Service
        page.addView(titreSection("Service"))
        page.addView(carte(
            ligne(R.drawable.ic_power, vert, "Traduction",
                droite = interrupteur(Reglages.actif(this)) { Reglages.setActif(this, it); majBadge() }),
            ligne(R.drawable.ic_accessibility, bleu, "Accès à Snapchat", sousTitre = "",
                chevron = true) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.also { sousTitreAcces = it.findViewWithTag("sous") },
            ligne(R.drawable.ic_info, grisTuile, "Infos de l'application", chevron = true) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            }
        ))
        page.addView(notePied("Si Android affiche « Paramètre restreint » : ouvrez Infos de l'application, touchez ⋮ en haut à droite, puis « Autoriser les paramètres restreints »."))

        // ---- Conversations
        page.addView(titreSection("Conversations"))
        carteConversations = carteVide()
        page.addView(carteConversations)
        page.addView(notePied("Touchez « Choisir dans Snapchat », ouvrez la conversation, puis touchez la bulle bleue « Ajouter » en bas de l'écran."))

        // ---- Écrire
        page.addView(titreSection("Mes réponses"))
        page.addView(carte(
            ligne(R.drawable.ic_keyboard, indigo, "Traduire ce que j'écris",
                sousTitre = "Un bouton apparaît au-dessus du clavier",
                droite = interrupteur(Reglages.ecrire(this)) { Reglages.setEcrire(this, it) })
        ))
        page.addView(notePied("Votre message est traduit dans la langue de la personne (en anglais si elle ne vous a pas encore écrit)."))

        // ---- Langues
        page.addView(titreSection("Langues"))
        carteLangues = carteVide().apply { layoutTransition = null }
        page.addView(carteLangues)
        page.addView(notePied("Téléchargez à l'avance les langues de vos conversations, de préférence en Wi-Fi (environ 30 Mo chacune). Le français est inclus."))

        // ---- Mises à jour
        page.addView(titreSection("Mises à jour"))
        val ligneMaj = ligne(R.drawable.ic_refresh, bleu, "Rechercher des mises à jour",
            sousTitre = "Version ${versionInstallee().first}") { rechercherMaj() }
        sousTitreMaj = ligneMaj.findViewWithTag("sous")
        iconeMaj = ligneMaj.findViewWithTag("icone")
        page.addView(carte(
            ligneMaj,
            ligne(R.drawable.ic_code, noir, "Page du projet sur GitHub", chevron = true) {
                ouvrir(DEPOT)
            }
        ))

        // ---- Confidentialité
        page.addView(titreSection("Confidentialité"))
        page.addView(carte(
            ligne(R.drawable.ic_lock, grisTuile, "Vos messages restent sur le téléphone",
                sousTitre = "Seul l'écran de Snapchat est lu. La traduction se fait sans Internet, une fois la langue téléchargée.")
        ))

        val defile = ScrollView(this).apply {
            setBackgroundColor(fond)
            isVerticalScrollBarEnabled = false
            addView(page)
        }
        setContentView(defile)
        animerEntree(page)
    }

    override fun onResume() {
        super.onResume()
        Reglages.setSelection(this, false)
        majBadge()
        dessinerConversations()
        afficherLangues()
    }

    // ================================================================ sections

    private fun enTete(): View {
        val bloc = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, dp(8))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            elevation = dpf(6)
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            background = GradientDrawable().apply { cornerRadius = dpf(20); setColor(bleu) }
            clipToOutline = true
            setOnClickListener {
                animate().rotationBy(360f).setDuration(600)
                    .setInterpolator(DecelerateInterpolator()).start()
            }
        }
        bloc.addView(logo, LinearLayout.LayoutParams(dp(84), dp(84)))
        bloc.addView(TextView(this).apply {
            text = "Traduction Snap"
            textSize = 28f
            setTextColor(encre)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
        })
        bloc.addView(TextView(this).apply {
            text = "Vos conversations Snapchat, en français."
            textSize = 15f
            setTextColor(gris)
            gravity = Gravity.CENTER
        })
        badge = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(12), dp(5), dp(12), dp(5))
        }
        bloc.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
        return bloc
    }

    private fun majBadge() {
        val acces = serviceActive()
        val enMarche = acces && Reglages.actif(this)
        val (texte, couleur) = when {
            !acces -> "●  Accès à Snapchat à activer" to orange
            !enMarche -> "●  En pause" to grisTuile
            else -> "●  Actif" to vert
        }
        badge.text = texte
        badge.setTextColor(couleur)
        badge.background = GradientDrawable().apply {
            cornerRadius = dpf(14)
            setColor(Color.argb(38, Color.red(couleur), Color.green(couleur), Color.blue(couleur)))
        }
        if (::sousTitreAcces.isInitialized) {
            sousTitreAcces.text = if (acces) "Activé" else "À activer"
            sousTitreAcces.setTextColor(if (acces) vert else orange)
        }
    }

    // ---------------------------------------------------------- conversations

    private fun dessinerConversations() {
        val c = carteConversations
        c.removeAllViews()
        val lignes = ArrayList<View>()

        lignes += ligne(R.drawable.ic_chat, orange, "Choisir dans Snapchat",
            sousTitre = "Le plus simple, sans faute de frappe", chevron = true,
            couleurTitre = bleu) { choisirDansSnapchat() }

        for (nom in Reglages.conversations(this).sortedBy { it.lowercase() }) {
            val moins = boutonRond(R.drawable.ic_remove, rouge) {
                Reglages.retirerConversation(this, nom)
                dessinerConversations()
            }
            lignes += ligne(R.drawable.ic_person, grisTuile, nom, droite = moins)
        }

        lignes += if (saisieOuverte) ligneSaisie()
        else ligne(R.drawable.ic_edit, grisTuile, "Écrire un nom à la main") {
            saisieOuverte = true; dessinerConversations()
        }

        lignes += ligne(R.drawable.ic_public, violet, "Toutes les conversations",
            sousTitre = "Traduit tout, sans choisir",
            droite = interrupteur(Reglages.toutes(this)) { Reglages.setToutes(this, it) })

        remplirCarte(c, lignes)
    }

    private fun ligneSaisie(): View {
        val rangee = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(10), dp(6))
            minimumHeight = dp(52)
        }
        val saisie = EditText(this).apply {
            hint = "Nom, comme en haut de la conversation"
            textSize = 16f
            setTextColor(encre)
            setHintTextColor(gris)
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_DONE
            isSingleLine = true
        }
        val valider = {
            val t = saisie.text.toString().trim()
            if (t.isNotEmpty()) Reglages.ajouterConversation(this, t)
            saisieOuverte = false
            dessinerConversations()
        }
        saisie.setOnEditorActionListener { _, _, _ -> valider(); true }
        rangee.addView(saisie, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        rangee.addView(pilule("OK", bleu) { valider() })
        saisie.post { saisie.requestFocus() }
        return rangee
    }

    private fun choisirDansSnapchat() {
        if (!serviceActive()) {
            Toast.makeText(this, "Activez d'abord « Accès à Snapchat »", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val lancer = packageManager.getLaunchIntentForPackage(TraductionService.SNAPCHAT)
        if (lancer == null) {
            Toast.makeText(this, "Snapchat n'est pas installé", Toast.LENGTH_LONG).show()
            return
        }
        startActivity(lancer)
        // Activé après le départ, sinon onResume l'annulerait.
        window.decorView.postDelayed({ Reglages.setSelection(this, true) }, 300)
    }

    // ---------------------------------------------------------------- langues

    private fun modele(code: String) = TranslateRemoteModel.Builder(code).build()

    private fun afficherLangues() {
        gestionnaire.getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { modeles -> dessinerLangues(modeles.map { it.language }.toSet()) }
            .addOnFailureListener { dessinerLangues(emptySet()) }
    }

    private fun dessinerLangues(presentes: Set<String>) {
        val lignes = langues.map { (code, nom) ->
            val droite: View = when {
                code in enTelechargement -> ProgressBar(this).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(bleu)
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                }
                code in presentes -> ImageView(this).apply {
                    setImageResource(R.drawable.ic_check)
                    imageTintList = ColorStateList.valueOf(vert)
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                }
                else -> pilule("Obtenir", bleu) { telecharger(code, nom) }
            }
            val sous = when {
                code in enTelechargement -> "Téléchargement…"
                code in presentes -> "Prête"
                else -> null
            }
            ligne(R.drawable.ic_translate, turquoise, nom, sousTitre = sous, droite = droite,
                clic = if (code in presentes) ({ confirmerSuppression(code, nom) }) else null)
        }
        remplirCarte(carteLangues, lignes)
    }

    private fun telecharger(code: String, nom: String) {
        enTelechargement.add(code)
        afficherLangues()
        gestionnaire.download(modele(code), DownloadConditions.Builder().build())
            .addOnSuccessListener {
                enTelechargement.remove(code)
                Toast.makeText(this, "$nom : prête ✓", Toast.LENGTH_SHORT).show()
                afficherLangues()
            }
            .addOnFailureListener {
                enTelechargement.remove(code)
                Toast.makeText(this, "$nom : échec. Vérifiez votre connexion.", Toast.LENGTH_LONG).show()
                afficherLangues()
            }
    }

    private fun confirmerSuppression(code: String, nom: String) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer $nom ?")
            .setMessage("La langue sera retéléchargée si besoin.")
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Supprimer") { _, _ ->
                gestionnaire.deleteDownloadedModel(modele(code))
                    .addOnCompleteListener { afficherLangues() }
            }
            .show()
    }

    // ----------------------------------------------------------- mises à jour

    private fun versionInstallee(): Pair<String, Long> {
        val info = packageManager.getPackageInfo(packageName, 0)
        return (info.versionName ?: "?") to info.longVersionCode
    }

    private fun rechercherMaj() {
        if (majDisponible) { ouvrir(APK); return }
        sousTitreMaj.text = "Recherche…"
        sousTitreMaj.setTextColor(gris)
        val rotation = iconeMaj.animate().rotationBy(720f).setDuration(1400)
            .setInterpolator(LinearInterpolator())
        rotation.start()

        Thread {
            val enLigne = runCatching {
                val cx = URL("$VERSION_EN_LIGNE?t=${System.currentTimeMillis()}")
                    .openConnection() as HttpURLConnection
                cx.useCaches = false
                cx.connectTimeout = 8000
                cx.readTimeout = 8000
                val texte = cx.inputStream.bufferedReader().readText()
                cx.disconnect()
                Regex("""(\d+)\.(\d+)\.(\d+)""").find(texte)?.let {
                    it.value to it.groupValues[3].toLong()
                }
            }.getOrNull()

            runOnUiThread {
                val (nomLocal, codeLocal) = versionInstallee()
                when {
                    enLigne == null -> {
                        sousTitreMaj.text = "Impossible de vérifier. Vérifiez votre connexion."
                        sousTitreMaj.setTextColor(orange)
                    }
                    enLigne.second > codeLocal -> {
                        majDisponible = true
                        sousTitreMaj.text = "Version ${enLigne.first} disponible · touchez pour l'installer"
                        sousTitreMaj.setTextColor(bleu)
                        rebond(iconeMaj)
                    }
                    else -> {
                        sousTitreMaj.text = "À jour · version $nomLocal"
                        sousTitreMaj.setTextColor(vert)
                    }
                }
            }
        }.start()
    }

    private fun ouvrir(lien: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien))) }
    }

    private fun serviceActive(): Boolean {
        val attendu = ComponentName(this, TraductionService::class.java).flattenToString()
        val actifs = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return actifs.split(':').any { it.equals(attendu, ignoreCase = true) }
    }

    // ================================================================ composants

    private fun titreSection(t: String) = TextView(this).apply {
        text = t.uppercase()
        textSize = 13f
        letterSpacing = 0.04f
        setTextColor(gris)
        setPadding(dp(16), dp(26), dp(16), dp(7))
    }

    private fun notePied(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        setTextColor(gris)
        setLineSpacing(0f, 1.15f)
        setPadding(dp(16), dp(7), dp(16), 0)
    }

    private fun carteVide() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { cornerRadius = dpf(14); setColor(carte) }
        clipToOutline = true
        layoutTransition = LayoutTransition().apply {
            enableTransitionType(LayoutTransition.CHANGING)
            setDuration(220)
        }
    }

    private fun carte(vararg lignes: View) = carteVide().also { remplirCarte(it, lignes.toList()) }

    private fun remplirCarte(c: LinearLayout, lignes: List<View>) {
        c.removeAllViews()
        lignes.forEachIndexed { i, l ->
            if (i > 0) c.addView(View(this).apply { setBackgroundColor(trait) },
                LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(58) })
            c.addView(l, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    /** Une ligne façon Réglages du Mac : tuile colorée, titre, sous-titre, élément à droite. */
    private fun ligne(
        icone: Int, teinte: Int, titre: String,
        sousTitre: String? = null,
        droite: View? = null,
        chevron: Boolean = false,
        couleurTitre: Int? = null,
        clic: (() -> Unit)? = null
    ): LinearLayout {
        val rangee = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            minimumHeight = dp(52)
        }

        val tuile = FrameLayout(this).apply {
            background = GradientDrawable().apply { cornerRadius = dpf(8); setColor(teinte) }
        }
        tuile.addView(ImageView(this).apply {
            setImageResource(icone)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            tag = "icone"
        }, FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
        rangee.addView(tuile, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) })

        val textes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textes.addView(TextView(this).apply {
            text = titre
            textSize = 16f
            setTextColor(couleurTitre ?: encre)
        })
        if (sousTitre != null) {
            textes.addView(TextView(this).apply {
                text = sousTitre
                textSize = 13f
                setTextColor(gris)
                tag = "sous"
                setPadding(0, dp(1), 0, 0)
                visibility = if (sousTitre.isEmpty() && droite == null && !chevron) View.GONE else View.VISIBLE
            })
        }
        rangee.addView(textes, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        if (droite != null) {
            (droite.parent as? ViewGroup)?.removeView(droite)
            rangee.addView(droite)
        }
        if (chevron) {
            rangee.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron)
                imageTintList = ColorStateList.valueOf(gris)
                alpha = 0.6f
            }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginStart = dp(6) })
        }

        if (clic != null) {
            rangee.background = RippleDrawable(ColorStateList.valueOf(appui), null,
                GradientDrawable().apply { setColor(Color.WHITE) })
            rangee.setOnClickListener { clic() }
            effetAppui(rangee, 0.98f)
        }
        return rangee
    }

    private fun interrupteur(valeur: Boolean, change: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = valeur
        val etats = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(etats, intArrayOf(Color.WHITE, Color.WHITE))
        trackTintList = ColorStateList(etats, intArrayOf(vert, if (nuit) 0xFF39393D.toInt() else 0xFFE9E9EA.toInt()))
        trackTintMode = android.graphics.PorterDuff.Mode.SRC
        setOnCheckedChangeListener { v, b ->
            change(b)
            v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(90).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f))
                    .setDuration(200).start()
            }.start()
        }
    }

    private fun pilule(t: String, couleur: Int, action: () -> Unit) = TextView(this).apply {
        text = t
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(couleur)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dpf(16)
            setColor(Color.argb(32, Color.red(couleur), Color.green(couleur), Color.blue(couleur)))
        }
        setOnClickListener { action() }
        effetAppui(this, 0.92f)
    }

    private fun boutonRond(icone: Int, couleur: Int, action: () -> Unit) = FrameLayout(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(couleur) }
        addView(ImageView(this@MainActivity).apply {
            setImageResource(icone)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
        setOnClickListener {
            animate().scaleX(0f).scaleY(0f).setDuration(160).withEndAction { action() }.start()
        }
    }

    // ================================================================ animations

    /** Le bouton se tasse légèrement sous le doigt, puis rebondit. */
    private fun effetAppui(v: View, echelle: Float) {
        v.setOnTouchListener { vue, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    vue.animate().scaleX(echelle).scaleY(echelle).setDuration(90)
                        .setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    vue.animate().scaleX(1f).scaleY(1f).setDuration(260)
                        .setInterpolator(OvershootInterpolator(2.5f)).start()
            }
            false
        }
    }

    private fun rebond(v: View) {
        v.scaleX = 0.6f; v.scaleY = 0.6f
        v.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(4f))
            .setDuration(400).start()
    }

    /** Les blocs arrivent l'un après l'autre en glissant doucement. */
    private fun animerEntree(page: LinearLayout) {
        for (i in 0 until page.childCount) {
            val v = page.getChildAt(i)
            v.alpha = 0f
            v.translationY = dpf(18)
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(40L * i).setDuration(380)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }
}
