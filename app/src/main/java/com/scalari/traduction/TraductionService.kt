package com.scalari.traduction

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

/**
 * Lit l'écran de Snapchat, repère les messages qui ne sont pas en français
 * et affiche leur traduction exactement par-dessus, sans rien toucher dans Snapchat.
 */
class TraductionService : AccessibilityService() {

    companion object {
        const val SNAPCHAT = "com.snapchat.android"
        private const val CIBLE = TranslateLanguage.FRENCH
        private const val PAS_A_TRADUIRE = "\u0000"
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private var calque: FrameLayout? = null

    private lateinit var identifieur: LanguageIdentifier
    private val traducteurs = HashMap<String, Translator>()
    private val modelesPrets = HashSet<String>()

    /** texte original -> traduction (ou PAS_A_TRADUIRE) */
    private val cache = LruCache<String, String>(1000)
    private val enCours = HashSet<String>()

    private data class Bloc(val texte: String, val zone: Rect)
    private var derniersBlocs: List<Bloc> = emptyList()

    private val analyse = Runnable { analyserEcran() }

    /**
     * Android n'envoie au service QUE les évènements de Snapchat (voir accessibility_config.xml) :
     * le service ne lit jamais les autres applis (banque, messages, mots de passe...).
     * Comme on ne reçoit rien quand on quitte Snapchat, on vérifie régulièrement,
     * tant qu'une traduction est affichée, que Snapchat est toujours au premier plan.
     */
    private val surveillance = object : Runnable {
        override fun run() {
            if (calque?.visibility != View.VISIBLE) return
            if (rootInActiveWindow?.packageName?.toString() != SNAPCHAT) {
                viderCalque()
                return
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        identifieur = LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.5f).build()
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val paquet = event.packageName?.toString()
        if (paquet == packageName) return
        if (paquet != SNAPCHAT) {
            // On a quitté Snapchat : on efface tout de suite.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                handler.removeCallbacks(analyse)
                viderCalque()
            }
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            // Pendant un défilement, les positions changent : on cache, puis on recalcule.
            calque?.visibility = View.INVISIBLE
        }
        handler.removeCallbacks(analyse)
        handler.postDelayed(analyse, 250)
    }

    override fun onInterrupt() {
        viderCalque()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        retirerCalque()
        traducteurs.values.forEach { it.close() }
        traducteurs.clear()
        if (::identifieur.isInitialized) identifieur.close()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- lecture

    private fun analyserEcran() {
        if (!Reglages.actif(this)) { viderCalque(); return }

        val racine = rootInActiveWindow
        if (racine == null || racine.packageName?.toString() != SNAPCHAT) {
            viderCalque(); return
        }

        val hauteur = resources.displayMetrics.heightPixels
        val textes = ArrayList<Bloc>()
        collecter(racine, textes)

        // Est-on dans une conversation choisie ? On cherche le nom en haut de l'écran.
        if (!Reglages.toutes(this)) {
            val noms = Reglages.conversations(this).map { it.lowercase() }
            val enTete = textes.filter { it.zone.top < hauteur * 0.15 }
            val trouvee = enTete.any { b ->
                val t = b.texte.lowercase()
                noms.any { n -> n.isNotEmpty() && (t == n || t.contains(n)) }
            }
            if (!trouvee) { viderCalque(); return }
        }

        // Messages : sous l'en-tête, et assez longs pour qu'on reconnaisse la langue.
        val messages = textes.filter {
            it.zone.top > hauteur * 0.10 && it.texte.count { c -> c.isLetter() } >= 2
        }

        val aAfficher = ArrayList<Bloc>()
        for (m in messages) {
            val trad = cache.get(m.texte)
            when {
                trad == null -> demanderTraduction(m.texte)
                trad != PAS_A_TRADUIRE -> aAfficher.add(Bloc(trad, m.zone))
            }
        }
        derniersBlocs = aAfficher
        dessiner(aAfficher)
    }

    private fun collecter(n: AccessibilityNodeInfo?, sortie: MutableList<Bloc>) {
        if (n == null) return
        if (!n.isVisibleToUser) return
        val texte = n.text?.toString()?.trim()
        if (!texte.isNullOrEmpty() && !n.isEditable) {
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.width() > 0 && r.height() > 0 && sortie.none { it.zone == r }) {
                sortie.add(Bloc(texte, r))
            }
        }
        for (i in 0 until n.childCount) collecter(n.getChild(i), sortie)
    }

    // ------------------------------------------------------------ traduction

    private fun demanderTraduction(texte: String) {
        if (!enCours.add(texte)) return
        identifieur.identifyLanguage(texte)
            .addOnSuccessListener { code ->
                val source = if (code == "und") null else TranslateLanguage.fromLanguageTag(code)
                if (source == null || source == CIBLE) {
                    cache.put(texte, PAS_A_TRADUIRE); enCours.remove(texte)
                } else {
                    traduire(texte, source)
                }
            }
            .addOnFailureListener { enCours.remove(texte) }
    }

    private fun traduire(texte: String, source: String) {
        val cle = "$source>$CIBLE"
        val traducteur = traducteurs.getOrPut(cle) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(CIBLE)
                    .build()
            )
        }
        val lancer = {
            traducteur.translate(texte)
                .addOnSuccessListener { resultat ->
                    cache.put(texte, resultat)
                    enCours.remove(texte)
                    handler.removeCallbacks(analyse)
                    handler.postDelayed(analyse, 50)
                }
                .addOnFailureListener { enCours.remove(texte) }
        }
        if (cle in modelesPrets) { lancer(); return }
        // Premier usage d'une langue : le modèle (~30 Mo) se télécharge une fois.
        traducteur.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener { modelesPrets.add(cle); lancer() }
            .addOnFailureListener { enCours.remove(texte) }
    }

    // ------------------------------------------------------------- affichage

    private fun assurerCalque(): FrameLayout {
        calque?.let { return it }
        val vue = FrameLayout(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windowManager.addView(vue, params)
        calque = vue
        // Une fois placé, on redessine avec le bon décalage.
        vue.post { dessiner(derniersBlocs) }
        return vue
    }

    private fun dessiner(blocs: List<Bloc>) {
        if (blocs.isEmpty()) { viderCalque(); return }
        val vue = assurerCalque()
        vue.removeAllViews()

        val origine = IntArray(2)
        vue.getLocationOnScreen(origine)

        val sombre = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val fond = if (sombre) Color.BLACK else Color.WHITE
        val encre = if (sombre) Color.WHITE else Color.BLACK

        for (b in blocs) {
            val tv = TextView(this)
            tv.text = b.texte
            tv.setTextColor(encre)
            tv.setBackgroundColor(fond)
            tv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            tv.includeFontPadding = false
            tv.setAutoSizeTextTypeUniformWithConfiguration(
                7, 16, 1, TypedValue.COMPLEX_UNIT_SP
            )
            val lp = FrameLayout.LayoutParams(b.zone.width(), b.zone.height())
            lp.leftMargin = b.zone.left - origine[0]
            lp.topMargin = b.zone.top - origine[1]
            vue.addView(tv, lp)
        }
        vue.visibility = View.VISIBLE
        handler.removeCallbacks(surveillance)
        handler.postDelayed(surveillance, 500)
    }

    private fun viderCalque() {
        derniersBlocs = emptyList()
        calque?.removeAllViews()
        calque?.visibility = View.INVISIBLE
    }

    private fun retirerCalque() {
        calque?.let { runCatching { windowManager.removeView(it) } }
        calque = null
    }
}
