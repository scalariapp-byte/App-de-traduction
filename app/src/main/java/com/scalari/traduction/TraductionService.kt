package com.scalari.traduction

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/**
 * Lit l'écran de Snapchat (et uniquement Snapchat), repère les messages qui ne sont pas
 * en français et affiche leur traduction exactement par-dessus.
 * Propose aussi de traduire le message qu'on est en train d'écrire.
 */
class TraductionService : AccessibilityService() {

    companion object {
        const val SNAPCHAT = "com.snapchat.android"
        private const val CIBLE = TranslateLanguage.FRENCH
        private const val PAS_A_TRADUIRE = "\u0000"
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager

    private var calque: FrameLayout? = null          // traductions par-dessus les messages
    private var contenu: FrameLayout? = null         // ce qui glisse pendant le défilement
    private var pastille: LinearLayout? = null       // « Ajouter cette conversation »
    private var boutonEcrire: LinearLayout? = null   // « Traduire mon message »

    private lateinit var identifieur: LanguageIdentifier
    private val traducteurs = HashMap<String, Translator>()
    private val modelesPrets = HashSet<String>()

    /** texte original -> traduction (ou PAS_A_TRADUIRE) */
    private val cache = LruCache<String, String>(1000)
    private val enCours = HashSet<String>()

    /** Un texte à l'écran, sa position, et l'élément de Snapchat qu'il recouvre. */
    private data class Bloc(
        val texte: String, val zone: Rect,
        val noeud: AccessibilityNodeInfo? = null, val original: String = texte
    )
    private var derniersBlocs: List<Bloc> = emptyList()

    private var nomDetecte: String? = null
    private var conversationCourante: String? = null
    private var champ: AccessibilityNodeInfo? = null
    private var traductionEcritureEnCours = false

    private val analyse = Runnable {
        analysePrevue = false
        derniereAnalyse = android.os.SystemClock.uptimeMillis()
        try { analyserEcran() } catch (e: Exception) { toutCacher() }
    }

    /**
     * Android n'envoie au service QUE les évènements de Snapchat (voir accessibility_config.xml) :
     * le service ne lit jamais les autres applis (banque, messages, mots de passe...).
     * Comme on ne reçoit rien quand on quitte Snapchat, on vérifie régulièrement,
     * tant que quelque chose est affiché, que Snapchat est toujours au premier plan.
     */
    private val surveillance = object : Runnable {
        override fun run() {
            if (!quelqueChoseAffiche()) return
            if (!autorisee(rootInActiveWindow?.packageName?.toString())) {
                toutCacher()
                return
            }
            handler.postDelayed(this, 150)
        }
    }

    private fun quelqueChoseAffiche() =
        calque?.visibility == View.VISIBLE || pastille != null || boutonEcrire != null ||
            boutonTraduire != null || carteTraduction != null

    private fun lancerSurveillance() {
        handler.removeCallbacks(surveillance)
        handler.postDelayed(surveillance, 150)
    }

    /** Applis choisies (jamais une appli sensible : double vérification ici). */
    private var applis: Set<String> = emptySet()

    private fun autorisee(paquet: String?): Boolean =
        paquet != null && paquet in applis && !Sensibles.estSensible(paquet)

    private val ecouteReglages = SharedPreferences.OnSharedPreferenceChangeListener { _, cle ->
        if (cle == Reglages.CLE_APPLIS_PUBLIQUE) appliquerApplis()
        else handler.post { planifierAnalyse() }
    }

    /**
     * On dit à Android de n'envoyer au service QUE les évènements des applis choisies.
     * Les autres (banque, santé...) ne lui parviennent jamais.
     */
    private fun appliquerApplis() {
        applis = Reglages.applis(this)
        val info = serviceInfo ?: return
        // Une liste vide voudrait dire « toutes les applis » : on l'évite absolument.
        info.packageNames = if (applis.isEmpty()) arrayOf("$packageName.aucune")
            else applis.toTypedArray()
        serviceInfo = info
        if (applis.isEmpty()) handler.post { toutCacher() }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        registerReceiver(reveil, android.content.IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        })
        appliquerApplis()
        Reglages.ecouter(this, ecouteReglages)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        identifieur = LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.5f).build()
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { traiterEvenement(event) } catch (_: Exception) { }
    }

    /** Écran rallumé / téléphone déverrouillé : on relit l'écran plusieurs fois, le temps qu'il revienne. */
    private val reveil = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context?, i: Intent?) {
            if (i?.action == Intent.ACTION_SCREEN_OFF) { toutCacher(); return }
            for (delai in longArrayOf(300, 900, 2000)) handler.postDelayed({ planifierAnalyse() }, delai)
        }
    }

    private fun traiterEvenement(event: AccessibilityEvent?) {
        if (event == null) return
        val paquet = event.packageName?.toString()
        if (paquet == packageName) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            // Changement de fenêtre (accueil, applis récentes...) : on vérifie tout de suite.
            if (!autorisee(rootInActiveWindow?.packageName?.toString())) toutCacher()
            else planifierAnalyse()
            return
        }
        if (!autorisee(paquet)) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                handler.removeCallbacks(analyse)
                analysePrevue = false
                toutCacher()
            }
            return
        }
        // Appui long sur un message : on retient son texte et on propose « Traduire ».
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED && Reglages.actif(this)) {
            texteDuNoeud(event.source)?.let { proposerTraduction(it) }
        }
        // Défilement : à chaque image de l'écran, chaque traduction relit la position
        // exacte de SON message et s'y recolle. Elle suit le doigt avec Snapchat.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            dernierMouvement = android.os.SystemClock.uptimeMillis()
            lancerSuivi()
        }
        // Et on refait une lecture complète régulièrement (nouveaux messages, etc.).
        planifierAnalyse()
    }

    // ----------------------------------------------------- suivi image par image

    /** Chaque traduction affichée, avec le message qu'elle recouvre. */
    private var suivis: List<Pair<Bloc, TextView>> = emptyList()
    private var dernierMouvement = 0L
    private var suiviEnCours = false
    private val choregraphe by lazy { android.view.Choreographer.getInstance() }
    private val rectSuivi = Rect()

    private val imageSuivante = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            recoller()
            // On continue tant que ça bouge (et un petit peu après, pour l'élan du doigt).
            if (android.os.SystemClock.uptimeMillis() - dernierMouvement < 250 && suivis.isNotEmpty()) {
                choregraphe.postFrameCallback(this)
            } else suiviEnCours = false
        }
    }

    private fun lancerSuivi() {
        if (suiviEnCours || suivis.isEmpty()) return
        suiviEnCours = true
        choregraphe.postFrameCallback(imageSuivante)
    }

    /** Recolle chaque traduction sur la position actuelle de son message. */
    private fun recoller() {
        val vue = calque ?: return
        val origine = IntArray(2)
        vue.getLocationOnScreen(origine)
        for ((bloc, tv) in suivis) {
            val n = bloc.noeud
            if (n == null || !n.refresh() || !n.isVisibleToUser ||
                n.text?.toString()?.trim() != bloc.original) {
                // Le message a disparu ou Snapchat a réutilisé la case pour un autre : on cache.
                tv.visibility = View.INVISIBLE
                continue
            }
            n.getBoundsInScreen(rectSuivi)
            if (rectSuivi.height() <= 0) { tv.visibility = View.INVISIBLE; continue }
            val lp = tv.layoutParams as FrameLayout.LayoutParams
            tv.translationX = (rectSuivi.left - origine[0] - lp.leftMargin).toFloat()
            tv.translationY = (rectSuivi.top - origine[1] - lp.topMargin).toFloat()
            tv.visibility = View.VISIBLE
        }
    }

    private var analysePrevue = false
    private var derniereAnalyse = 0L

    private fun planifierAnalyse() {
        if (analysePrevue) return
        analysePrevue = true
        val attente = (70L - (android.os.SystemClock.uptimeMillis() - derniereAnalyse)).coerceAtLeast(16L)
        handler.postDelayed(analyse, attente)
    }

    override fun onInterrupt() {
        toutCacher()
    }

    override fun onDestroy() {
        Reglages.arreterEcoute(this, ecouteReglages)
        runCatching { unregisterReceiver(reveil) }
        handler.removeCallbacksAndMessages(null)
        retirerCalque()
        retirerPastille()
        retirerBoutonEcrire()
        traducteurs.values.forEach { it.close() }
        traducteurs.clear()
        if (::identifieur.isInitialized) identifieur.close()
        super.onDestroy()
    }

    private fun toutCacher() {
        viderCalque()
        retirerBoutonTraduire()
        retirerCarte()
        retirerPastille()
        retirerBoutonEcrire()
    }

    // ---------------------------------------------------------------- lecture

    private fun analyserEcran() {
        val racine = rootInActiveWindow
        if (racine == null || !autorisee(racine.packageName?.toString())) {
            toutCacher(); return
        }

        // Lancement au démarrage désactivé : on attend que l'appli soit ouverte une fois.
        if (!Reglages.autorise(this)) { toutCacher(); return }

        val hauteur = resources.displayMetrics.heightPixels
        val textes = ArrayList<Bloc>()
        champ = null
        enAvance.clear()
        collecter(racine, textes)

        // Le nom de la conversation : le premier texte tout en haut de l'écran.
        val enTete = textes.filter { it.zone.top < hauteur * 0.15 }
        nomDetecte = enTete
            .filter { it.texte.length <= 40 && it.texte.any { c -> c.isLetter() } }
            .minWithOrNull(compareBy({ it.zone.top }, { it.zone.left }))
            ?.texte

        // Mode « choisir dans Snapchat » : on montre la pastille d'ajout.
        if (Reglages.selection(this)) afficherPastille() else retirerPastille()

        if (!Reglages.actif(this)) {
            viderCalque(); retirerBoutonEcrire(); return
        }

        // Menu d'appui long de l'appli ouvert (Copier / Répondre...) : on propose « Traduire ».
        detecterMenu(textes)

        if (Reglages.mode(this) == 1) {
            // Mode « appui long » : rien par-dessus les messages.
            viderCalque(); majBoutonEcrire(); return
        }

        // Est-on dans une conversation choisie ?
        val noms = Reglages.conversations(this)
        val choisie = noms.firstOrNull { n ->
            val nn = n.lowercase()
            enTete.any { b -> val t = b.texte.lowercase(); t == nn || t.contains(nn) }
        }
        conversationCourante = choisie ?: if (Reglages.toutes(this)) nomDetecte else null
        if (choisie == null && !Reglages.toutes(this)) {
            viderCalque(); retirerBoutonEcrire(); return
        }

        // Messages : sous l'en-tête, assez longs, et jamais un nom.
        val aIgnorer = HashSet<String>()
        noms.forEach { aIgnorer.add(it.lowercase()) }
        nomDetecte?.let { aIgnorer.add(it.lowercase()) }
        conversationCourante?.let { aIgnorer.add(it.lowercase()) }
        // Seuls les textes entièrement dans l'en-tête sont des noms / titres.
        enTete.filter { it.zone.bottom < hauteur * 0.16 }.forEach { aIgnorer.add(it.texte.lowercase()) }
        // Un message coupé en haut de l'écran compte aussi : il suffit qu'on en voie un bout.
        val messages = textes.filter {
            it.zone.bottom > hauteur * 0.16 &&
                it.texte.count { c -> c.isLetter() } >= 2 &&
                it.texte.lowercase() !in aIgnorer &&
                !estEtiquette(it.texte)
        }

        val aAfficher = ArrayList<Bloc>()
        for (m in messages) {
            val trad = cache.get(m.texte)
            when {
                trad == null -> demanderTraduction(m.texte, conversationCourante)
                trad != PAS_A_TRADUIRE -> aAfficher.add(Bloc(adapter(trad, m.texte), m.zone, m.noeud, m.texte))
            }
        }
        // Traduction à l'avance : prête avant même que le message n'apparaisse.
        for (t in enAvance) {
            if (t.count { it.isLetter() } >= 2 && !estEtiquette(t) && cache.get(t) == null)
                demanderTraduction(t, conversationCourante)
        }
        derniersBlocs = aAfficher
        dessiner(aAfficher)

        majBoutonEcrire()
    }

    /**
     * Snapchat écrit le nom de l'expéditeur au-dessus des messages, en MAJUSCULES
     * (« MOI », « ALEX »...). Ce sont des noms, pas des messages : on ne les traduit pas.
     */
    private fun estEtiquette(t: String): Boolean {
        val lettres = t.filter { it.isLetter() }
        if (lettres.isEmpty()) return true
        val majuscules = lettres.all { it.isUpperCase() }
        val mots = t.trim().split(Regex("\\s+")).size
        return majuscules && mots <= 3 && t.length <= 30
    }

    /** Textes présents dans Snapchat mais pas encore visibles (juste au bord de l'écran). */
    private val enAvance = ArrayList<String>()

    private fun collecter(n: AccessibilityNodeInfo?, sortie: MutableList<Bloc>) {
        if (n == null) return
        if (!n.isVisibleToUser) {
            // Message juste hors de l'écran : on le traduira à l'avance.
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && !n.isEditable }?.let { enAvance += it }
            for (i in 0 until n.childCount) collecter(n.getChild(i), sortie)
            return
        }
        if (n.isEditable) {
            if (champ == null) champ = n
        } else {
            val texte = n.text?.toString()?.trim()
            if (!texte.isNullOrEmpty()) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0 && sortie.none { it.zone == r }) {
                    sortie.add(Bloc(texte, r, n))
                }
            }
        }
        for (i in 0 until n.childCount) collecter(n.getChild(i), sortie)
    }

    // ------------------------------------------------------------ traduction

    private fun nomLangue(code: String): String =
        Locale(code).getDisplayLanguage(Locale.FRENCH).ifEmpty { code }

    private fun traducteur(source: String, cible: String): Translator =
        traducteurs.getOrPut("$source>$cible") {
            Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(cible).build()
            )
        }

    /** Traduit, en téléchargeant le dictionnaire la première fois (~30 Mo). */
    private fun traduireTexte(
        texte: String, source: String, cible: String,
        ok: (String) -> Unit, echec: () -> Unit
    ) {
        val cle = "$source>$cible"
        val t = traducteur(source, cible)
        val lancer = {
            t.translate(texte).addOnSuccessListener { ok(it) }.addOnFailureListener { echec() }
        }
        if (cle in modelesPrets) { lancer(); return }
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener { modelesPrets.add(cle); lancer() }
            .addOnFailureListener { echec() }
    }

    private fun demanderTraduction(texte: String, conversation: String?) {
        if (!enCours.add(texte)) return
        identifieur.identifyLanguage(texte)
            .addOnSuccessListener { code ->
                val source = if (code == "und") null else TranslateLanguage.fromLanguageTag(code)
                if (source == null || source == CIBLE) {
                    cache.put(texte, PAS_A_TRADUIRE); enCours.remove(texte)
                } else {
                    // On retient la langue de la personne pour traduire nos réponses.
                    if (conversation != null) Reglages.setLangue(this, conversation, source)
                    traduireTexte(texte, source, CIBLE,
                        ok = { resultat ->
                            // Entre amis on se tutoie : « vous » → « tu ».
                            cache.put(texte, resultat)
                            enCours.remove(texte)
                            planifierAnalyse()
                        },
                        echec = { enCours.remove(texte) })
                }
            }
            .addOnFailureListener { enCours.remove(texte) }
    }

    // ------------------------------------------------- outils d'affichage

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun sombre() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    private fun parametres(touchable: Boolean, plein: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val taille = if (plein) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT
        val p = WindowManager.LayoutParams(
            taille, taille,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags, PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        return p
    }

    /** Une pastille arrondie, style bulle système, avec une icône et un texte. */
    // ------------------------------------------- « Traduire » après un appui long

    private val libellesMenu = setOf("copier", "copy", "répondre", "reply", "enregistrer dans le chat",
        "save in chat", "transférer", "forward", "supprimer", "delete", "réagir", "react",
        "plus", "more", "épingler", "pin", "modifier", "edit", "annuler", "cancel")

    private var boutonTraduire: LinearLayout? = null
    private var carteTraduction: LinearLayout? = null
    private var texteChoisi: String? = null
    private var dernierAppuiLong = 0L

    /** Le texte le plus long d'un élément et de ce qu'il contient (le message touché). */
    private fun texteDuNoeud(n: AccessibilityNodeInfo?): String? {
        if (n == null) return null
        var meilleur: String? = null
        fun parcourir(x: AccessibilityNodeInfo?, profondeur: Int) {
            if (x == null || profondeur > 6) return
            val t = x.text?.toString()?.trim()
            if (!t.isNullOrEmpty() && t.count { it.isLetter() } >= 2 && !estEtiquette(t) &&
                t.lowercase() !in libellesMenu && t.length > (meilleur?.length ?: 0)) meilleur = t
            for (i in 0 until x.childCount) parcourir(x.getChild(i), profondeur + 1)
        }
        parcourir(n, 0)
        return meilleur
    }

    /** Si le menu d'appui long est ouvert, on prend le message qu'il montre. */
    private fun detecterMenu(textes: List<Bloc>) {
        val menuOuvert = textes.count { it.texte.lowercase() in libellesMenu } >= 2
        if (!menuOuvert) {
            if (android.os.SystemClock.uptimeMillis() - dernierAppuiLong > 1500) retirerBoutonTraduire()
            return
        }
        if (boutonTraduire != null) return
        val haut = textes.filter { it.texte.lowercase() in libellesMenu }.minOf { it.zone.top }
        val message = textes.filter {
            it.zone.bottom <= haut && it.texte.count { c -> c.isLetter() } >= 2 &&
                !estEtiquette(it.texte) && it.texte.lowercase() !in libellesMenu
        }.maxByOrNull { it.zone.bottom }?.texte ?: return
        proposerTraduction(message)
    }

    /** Petit bouton discret « Traduire », en bas de l'écran, sous le menu. */
    private fun proposerTraduction(texte: String) {
        dernierAppuiLong = android.os.SystemClock.uptimeMillis()
        texteChoisi = texte
        retirerCarte()
        if (boutonTraduire == null) {
            val (vue, _) = creerPilule(R.drawable.ic_translate, "Traduire",
                if (sombre()) Color.parseColor("#FF2C2C2E") else Color.parseColor("#FF1C1C1E"))
            vue.setOnClickListener { traduireChoisi() }
            val p = parametres(touchable = true, plein = false)
            p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            p.y = dp(28)
            windowManager.addView(vue, p)
            apparition(vue)
            boutonTraduire = vue
        }
        lancerSurveillance()
    }

    private fun traduireChoisi() {
        val texte = texteChoisi ?: return
        retirerBoutonTraduire()
        afficherCarte("…")
        identifieur.identifyLanguage(texte)
            .addOnSuccessListener { code ->
                val source = if (code == "und") TranslateLanguage.ENGLISH
                    else TranslateLanguage.fromLanguageTag(code) ?: TranslateLanguage.ENGLISH
                if (source == CIBLE) { afficherCarte(texte); return@addOnSuccessListener }
                traduireTexte(texte, source, CIBLE,
                    ok = { afficherCarte(adapter(it, texte)) },
                    echec = { afficherCarte("Traduction impossible pour l'instant") })
            }
            .addOnFailureListener { afficherCarte("Traduction impossible pour l'instant") }
    }

    /** Carte arrondie avec la traduction ; un appui la ferme. */
    private fun afficherCarte(traduction: String) {
        val carte = carteTraduction ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(if (sombre()) Color.parseColor("#F22C2C2E") else Color.parseColor("#F2FFFFFF"))
            }
            elevation = dp(10).toFloat()
            addView(TextView(this@TraductionService).apply {
                text = "TRADUCTION"
                textSize = 11f
                letterSpacing = 0.06f
                setTextColor(Color.parseColor("#FF8E8E93"))
            })
            addView(TextView(this@TraductionService).apply {
                textSize = 16f
                setTextColor(if (sombre()) Color.WHITE else Color.parseColor("#FF1C1C1E"))
                setPadding(0, dp(6), 0, 0)
                tag = "texte"
            })
            setOnClickListener { retirerCarte() }
        }.also { v ->
            val p = parametres(touchable = true, plein = false)
            p.width = resources.displayMetrics.widthPixels - dp(32)
            p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            p.y = dp(28)
            windowManager.addView(v, p)
            apparition(v)
            carteTraduction = v
        }
        carte.findViewWithTag<TextView>("texte").text = traduction
        lancerSurveillance()
    }

    private fun retirerBoutonTraduire() {
        boutonTraduire?.let { runCatching { windowManager.removeView(it) } }
        boutonTraduire = null
    }

    private fun retirerCarte() {
        carteTraduction?.let { runCatching { windowManager.removeView(it) } }
        carteTraduction = null
    }

    private fun creerPilule(icone: Int, texte: String, fond: Int): Pair<LinearLayout, TextView> {
        val pilule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(fond)
            }
            elevation = dp(8).toFloat()
        }
        pilule.addView(ImageView(this).apply {
            setImageResource(icone)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }, LinearLayout.LayoutParams(dp(20), dp(20)))
        val tv = TextView(this).apply {
            text = texte
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(8), 0, 0, 0)
            maxLines = 1
        }
        pilule.addView(tv)
        return pilule to tv
    }

    private fun apparition(v: View) {
        v.alpha = 0f; v.scaleX = 0.85f; v.scaleY = 0.85f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setInterpolator(OvershootInterpolator(2f)).setDuration(280).start()
    }

    // ------------------------------------------- pastille « ajouter la conversation »

    private var textePastille: TextView? = null

    private fun afficherPastille() {
        val nom = nomDetecte
        val deja = nom != null && Reglages.conversations(this).any { it.equals(nom, ignoreCase = true) }
        val message = when {
            nom == null -> "Ouvrez une conversation…"
            deja -> "« $nom » déjà ajoutée ✓"
            else -> "Ajouter « $nom »"
        }
        if (pastille == null) {
            val (vue, tv) = creerPilule(R.drawable.ic_add, message, Color.parseColor("#FF007AFF"))
            // Petite croix pour annuler.
            vue.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_close)
                imageTintList = ColorStateList.valueOf(Color.argb(200, 255, 255, 255))
                setPadding(dp(12), 0, 0, 0)
                setOnClickListener {
                    Reglages.setSelection(this@TraductionService, false)
                    retirerPastille()
                }
            }, LinearLayout.LayoutParams(dp(32), dp(20)))
            tv.setOnClickListener { ajouterConversationDetectee() }
            val p = parametres(touchable = true, plein = false)
            p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            p.y = dp(140)
            windowManager.addView(vue, p)
            apparition(vue)
            pastille = vue
            textePastille = tv
        }
        textePastille?.text = message
        lancerSurveillance()
    }

    private fun ajouterConversationDetectee() {
        val nom = nomDetecte ?: return
        if (Reglages.conversations(this).any { it.equals(nom, ignoreCase = true) }) {
            // Déjà dans la liste : on ferme simplement la bulle.
            Reglages.setSelection(this, false)
            retirerPastille()
            return
        }
        Reglages.ajouterConversation(this, nom)
        Reglages.setSelection(this, false)
        retirerPastille()
        Toast.makeText(this, "« $nom » ajoutée ✓", Toast.LENGTH_SHORT).show()
        runCatching {
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }

    private fun retirerPastille() {
        pastille?.let { runCatching { windowManager.removeView(it) } }
        pastille = null
        textePastille = null
    }

    // ------------------------------------------- bouton « traduire mon message »

    private var texteEcrire: TextView? = null

    /** Langue choisie dans les Paramètres, sinon celle de la personne (anglais par défaut). */
    private fun langueDeReponse(): String =
        Reglages.langueReponse(this).takeIf { it.isNotEmpty() }
            ?: conversationCourante?.let { Reglages.langue(this, it) } ?: TranslateLanguage.ENGLISH

    /** Tu ou vous : réglage de la conversation, ou vouvoiement repéré dans le message d'origine. */
    private fun adapter(traduction: String, original: String): String {
        val vous = conversationCourante?.let { Reglages.vouvoie(this, it) } == true ||
            Tutoiement.formelDansOriginal(original)
        return if (vous) traduction else Tutoiement.appliquer(traduction)
    }

    private fun majBoutonEcrire() {
        val c = champ
        val texte = c?.takeIf { !it.isShowingHintText }?.text?.toString()?.trim()
        if (!Reglages.ecrire(this) || c == null || texte.isNullOrEmpty()) {
            if (!traductionEcritureEnCours) retirerBoutonEcrire()
            return
        }
        val zone = Rect()
        c.getBoundsInScreen(zone)
        val libelle = if (traductionEcritureEnCours) "Traduction…"
            else "Traduire en ${nomLangue(langueDeReponse())}"

        if (boutonEcrire == null) {
            val (vue, tv) = creerPilule(R.drawable.ic_translate, libelle,
                if (sombre()) Color.parseColor("#FF2C2C2E") else Color.parseColor("#FF1C1C1E"))
            vue.setOnClickListener { traduireMonMessage() }
            windowManager.addView(vue, parametres(touchable = true, plein = false))
            apparition(vue)
            boutonEcrire = vue
            texteEcrire = tv
        }
        texteEcrire?.text = libelle
        val p = boutonEcrire!!.layoutParams as WindowManager.LayoutParams
        p.x = zone.left
        p.y = (zone.top - dp(52)).coerceAtLeast(0)
        runCatching { windowManager.updateViewLayout(boutonEcrire, p) }
        lancerSurveillance()
    }

    private fun traduireMonMessage() {
        val c = champ ?: return
        c.refresh()
        val texte = c.text?.toString()?.trim()
        if (texte.isNullOrEmpty() || c.isShowingHintText) return
        val cible = langueDeReponse()
        traductionEcritureEnCours = true
        texteEcrire?.text = "Traduction…"

        identifieur.identifyLanguage(texte)
            .addOnSuccessListener { code ->
                val source = (if (code == "und") null else TranslateLanguage.fromLanguageTag(code))
                    ?: CIBLE
                if (source == cible) { traductionEcritureEnCours = false; majBoutonEcrire(); return@addOnSuccessListener }
                traduireTexte(texte, source, cible,
                    ok = { resultat ->
                        val args = Bundle().apply {
                            putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, resultat
                            )
                        }
                        c.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                        traductionEcritureEnCours = false
                        majBoutonEcrire()
                    },
                    echec = {
                        traductionEcritureEnCours = false
                        Toast.makeText(this, "Traduction impossible pour l'instant", Toast.LENGTH_SHORT).show()
                        majBoutonEcrire()
                    })
            }
            .addOnFailureListener { traductionEcritureEnCours = false; majBoutonEcrire() }
    }

    private fun retirerBoutonEcrire() {
        boutonEcrire?.let { runCatching { windowManager.removeView(it) } }
        boutonEcrire = null
        texteEcrire = null
    }

    // ------------------------------------------------- traductions des messages

    private fun assurerCalque(): FrameLayout {
        calque?.let { return it }
        val vue = FrameLayout(this)
        val interieur = FrameLayout(this)
        vue.addView(interieur, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        windowManager.addView(vue, parametres(touchable = false, plein = true))
        calque = vue
        contenu = interieur
        // Une fois placé, on redessine avec le bon décalage.
        vue.post { dessiner(derniersBlocs) }
        return vue
    }

    private fun dessiner(blocs: List<Bloc>) {
        if (blocs.isEmpty()) { viderCalque(); return }
        val vue = assurerCalque()
        val zone = contenu ?: return

        zone.translationY = 0f

        val origine = IntArray(2)
        vue.getLocationOnScreen(origine)

        // On n'affiche les traductions que dans la zone des messages
        // (jamais par-dessus l'en-tête ni la barre d'écriture, même en glissant).
        val hauteur = resources.displayMetrics.heightPixels
        // Bas de la zone : la barre d'écriture, et surtout le haut du clavier s'il est ouvert.
        var bas = champ?.let { c -> Rect().also { c.getBoundsInScreen(it) }.top }
            ?.takeIf { it > hauteur * 0.3 } ?: hauteur
        runCatching {
            for (w in windows) {
                if (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    val r = Rect(); w.getBoundsInScreen(r)
                    if (r.height() > 0) bas = minOf(bas, r.top)
                }
            }
        }
        vue.clipBounds = Rect(0, (hauteur * 0.14).toInt() - origine[1], vue.width.coerceAtLeast(1),
            bas - origine[1])

        val fond = if (sombre()) Color.BLACK else Color.WHITE
        // Même teinte que le texte de Snapchat : un gris très foncé, pas du noir pur.
        val encre = if (sombre()) Color.parseColor("#FFE8E8E8") else Color.parseColor("#FF3A3A3C")

        // On garde les mêmes étiquettes d'une fois sur l'autre et on les déplace :
        // pas d'effacement, donc pas de clignotement.
        while (zone.childCount > blocs.size) zone.removeViewAt(zone.childCount - 1)
        while (zone.childCount < blocs.size) {
            zone.addView(TextView(this).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                includeFontPadding = false
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                letterSpacing = 0.01f
                setAutoSizeTextTypeUniformWithConfiguration(7, 15, 1, TypedValue.COMPLEX_UNIT_SP)
            }, FrameLayout.LayoutParams(0, 0))
        }

        val couples = ArrayList<Pair<Bloc, TextView>>()
        blocs.forEachIndexed { i, b ->
            val tv = zone.getChildAt(i) as TextView
            couples += b to tv
            tv.translationX = 0f
            tv.translationY = 0f
            tv.visibility = View.VISIBLE
            if (tv.text.toString() != b.texte) tv.text = b.texte
            tv.setTextColor(encre)
            val taille = tailleTexte(b)
            if (taille != tv.tag) {
                tv.tag = taille
                tv.setAutoSizeTextTypeUniformWithConfiguration(
                    minOf(dp(8), taille), taille, 1, TypedValue.COMPLEX_UNIT_PX)
            }
            tv.setBackgroundColor(fond)
            val lp = tv.layoutParams as FrameLayout.LayoutParams
            val g = b.zone.left - origine[0]
            val h = b.zone.top - origine[1]
            if (lp.width != b.zone.width() || lp.height != b.zone.height() ||
                lp.leftMargin != g || lp.topMargin != h) {
                lp.width = b.zone.width()
                lp.height = b.zone.height()
                lp.leftMargin = g
                lp.topMargin = h
                tv.layoutParams = lp
            }
        }
        suivis = couples
        // Apparition en fondu si elles étaient cachées.
        vue.animate().cancel()
        if (vue.visibility != View.VISIBLE || vue.alpha < 1f) {
            if (vue.visibility != View.VISIBLE) vue.alpha = 0f
            vue.visibility = View.VISIBLE
            vue.animate().alpha(1f).setDuration(160).start()
        }
        lancerSurveillance()
        // Si ça bouge encore, le suivi image par image reprend aussitôt.
        if (android.os.SystemClock.uptimeMillis() - dernierMouvement < 250) lancerSuivi()
    }

    /** Taille de police du message d'origine : on s'adapte à Snapchat, même s'il change. */
    private val taillesConnues = LruCache<String, Int>(300)

    private fun tailleTexte(b: Bloc): Int {
        taillesConnues.get(b.original)?.let { return it }
        val parDefaut = (15 * resources.displayMetrics.scaledDensity).toInt()
        val n = b.noeud ?: return parDefaut
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return parDefaut
        val taille = runCatching {
            n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_RENDERING_INFO_KEY, Bundle())
            n.extraRenderingInfo?.textSizeInPx?.toInt()
        }.getOrNull()?.takeIf { it > 0 } ?: parDefaut
        taillesConnues.put(b.original, taille)
        return taille
    }

    private fun viderCalque() {
        suivis = emptyList()
        derniersBlocs = emptyList()
        val vue = calque ?: return
        if (vue.visibility != View.VISIBLE || vue.alpha == 0f) {
            contenu?.removeAllViews(); vue.visibility = View.INVISIBLE; return
        }
        // Les traductions s'effacent en douceur (fenêtre réduite, appli quittée...).
        vue.animate().cancel()
        vue.animate().alpha(0f).setDuration(220).withEndAction {
            if (suivis.isEmpty()) {
                contenu?.removeAllViews()
                vue.visibility = View.INVISIBLE
            }
        }.start()
    }

    private fun retirerCalque() {
        calque?.let { runCatching { windowManager.removeView(it) } }
        calque = null
        contenu = null
    }
}
