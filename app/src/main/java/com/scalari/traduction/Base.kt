package com.scalari.traduction

import android.animation.LayoutTransition
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Couleurs, composants façon « Réglages du Mac » et animations, communs aux écrans. */
abstract class Base : Activity() {

    // ---------------------------------------------------------------- couleurs

    protected var nuit = false
    private var themeApplique = 0

    override fun onResume() {
        super.onResume()
        // Thème changé dans les Paramètres : on redessine l'écran.
        if (Reglages.theme(this) != themeApplique) recreate()
    }
    protected val fond get() = if (nuit) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    protected val carte get() = if (nuit) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
    protected val encre get() = if (nuit) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    protected val gris get() = if (nuit) 0xFF8E8E93.toInt() else 0xFF6C6C70.toInt()
    protected val trait get() = if (nuit) 0xFF38383A.toInt() else 0xFFE0E0E5.toInt()
    protected val appui get() = if (nuit) 0x22FFFFFF else 0x14000000
    protected val bleu get() = if (nuit) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
    protected val vert get() = if (nuit) 0xFF30D158.toInt() else 0xFF34C759.toInt()
    protected val rouge get() = if (nuit) 0xFFFF453A.toInt() else 0xFFFF3B30.toInt()
    protected val orange = 0xFFFF9500.toInt()
    protected val violet = 0xFFAF52DE.toInt()
    protected val indigo = 0xFF5856D6.toInt()
    protected val turquoise = 0xFF30B0C7.toInt()
    protected val grisTuile = 0xFF8E8E93.toInt()
    protected val noir = 0xFF333336.toInt()

    protected fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    protected fun dpf(v: Int) = v * resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemeSombre = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        themeApplique = Reglages.theme(this)
        nuit = when (themeApplique) { 1 -> false; 2 -> true; else -> systemeSombre }
        window.statusBarColor = fond
        window.navigationBarColor = fond
        if (!nuit) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    /** Page verticale défilante, avec animation douce quand un bloc s'ouvre ou se ferme. */
    protected fun nouvellePage(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(40))
        layoutTransition = LayoutTransition().apply {
            enableTransitionType(LayoutTransition.CHANGING)
            setDuration(240)
        }
    }

    protected fun afficherPage(page: LinearLayout) {
        setContentView(ScrollView(this).apply {
            setBackgroundColor(fond)
            isVerticalScrollBarEnabled = false
            addView(page)
        })
        animerEntree(page)
    }

    protected fun serviceActive(): Boolean {
        val attendu = ComponentName(this, TraductionService::class.java).flattenToString()
        val actifs = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return actifs.split(':').any { it.equals(attendu, ignoreCase = true) }
    }

    protected fun ouvrir(lien: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien))) }
    }

    // ================================================================ composants

    protected fun grandTitre(t: String) = TextView(this).apply {
        text = t
        textSize = 32f
        setTextColor(encre)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setPadding(dp(4), dp(8), 0, dp(4))
    }

    protected fun titreSection(t: String) = TextView(this).apply {
        text = t.uppercase()
        textSize = 13f
        letterSpacing = 0.04f
        setTextColor(gris)
        setPadding(dp(16), dp(26), dp(16), dp(7))
    }

    protected fun notePied(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        setTextColor(gris)
        setLineSpacing(0f, 1.15f)
        setPadding(dp(16), dp(7), dp(16), 0)
    }

    protected fun carteVide(animee: Boolean = true) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { cornerRadius = dpf(14); setColor(carte) }
        clipToOutline = true
        if (animee) layoutTransition = LayoutTransition().apply {
            enableTransitionType(LayoutTransition.CHANGING)
            setDuration(220)
        }
    }

    protected fun carte(vararg lignes: View) = carteVide().also { remplirCarte(it, lignes.toList()) }

    protected fun separateur() = View(this).apply { setBackgroundColor(trait) }

    protected fun remplirCarte(c: LinearLayout, lignes: List<View>) {
        c.removeAllViews()
        lignes.forEachIndexed { i, l ->
            if (i > 0) c.addView(separateur(),
                LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(58) })
            (l.parent as? ViewGroup)?.removeView(l)
            c.addView(l, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    /** Une ligne façon Réglages du Mac : tuile colorée, titre, sous-titre, élément à droite. */
    protected fun ligne(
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
                tag = "chevron"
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

    /** Ligne avec la vraie icône d'une appli installée. */
    protected fun ligneAppli(
        icone: android.graphics.drawable.Drawable?, titre: String,
        sousTitre: String? = null, droite: View? = null, clic: (() -> Unit)? = null
    ): LinearLayout {
        val rangee = ligne(R.drawable.ic_apps, grisTuile, titre, sousTitre = sousTitre,
            droite = droite, clic = clic)
        if (icone != null) {
            val tuile = rangee.getChildAt(0) as FrameLayout
            tuile.background = null
            (tuile.getChildAt(0) as ImageView).apply {
                setImageDrawable(icone)
                imageTintList = null
                layoutParams = FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER)
            }
        }
        return rangee
    }

    /** Bloc qui se déroule quand on touche son titre (flèche qui tourne). */
    protected fun carteDeroulante(
        icone: Int, teinte: Int, titre: String, sousTitre: String?,
        contenu: () -> List<View>
    ): LinearLayout {
        val c = carteVide()
        val corps = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        var ouvert = false
        lateinit var tete: LinearLayout
        tete = ligne(icone, teinte, titre, sousTitre = sousTitre, chevron = true) {
            ouvert = !ouvert
            if (ouvert) {
                corps.removeAllViews()
                contenu().forEach { v ->
                    corps.addView(separateur(),
                        LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(58) })
                    corps.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                    v.alpha = 0f
                    v.animate().alpha(1f).setDuration(220).start()
                }
            }
            corps.visibility = if (ouvert) View.VISIBLE else View.GONE
            tete.findViewWithTag<View>("chevron")
                .animate().rotation(if (ouvert) 90f else 0f).setDuration(220).start()
        }
        c.addView(tete, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        c.addView(corps, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return c
    }

    /** Petit paragraphe d'explication, rangé à l'intérieur d'un bloc. */
    protected fun texteAide(t: String) = TextView(this).apply {
        text = t
        textSize = 14f
        setTextColor(gris)
        setLineSpacing(0f, 1.2f)
        setPadding(dp(58), dp(12), dp(16), dp(12))
    }

    /** Gros bouton bleu arrondi, pour l'action principale d'un écran. */
    protected fun boutonPrincipal(icone: Int, texte: String, action: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), GradientDrawable().apply {
                cornerRadius = dpf(14); setColor(bleu)
            }, null)
            elevation = dpf(2)
            addView(ImageView(this@Base).apply {
                setImageResource(icone)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
            }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
            addView(TextView(this@Base).apply {
                text = texte
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            setOnClickListener { action() }
            effetAppui(this, 0.96f)
        }

    /** Sélecteur à plusieurs choix, façon Mac (Automatique | Clair | Sombre). */
    protected fun selecteur(choix: List<String>, actuel: Int, change: (Int) -> Unit): LinearLayout {
        val barre = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dpf(10)
                setColor(if (nuit) 0xFF2C2C2E.toInt() else 0xFFE8E8ED.toInt())
            }
        }
        val cases = ArrayList<TextView>()
        fun peindre(sel: Int) = cases.forEachIndexed { i, t ->
            t.background = if (i == sel) GradientDrawable().apply {
                cornerRadius = dpf(8); setColor(if (nuit) 0xFF636366.toInt() else Color.WHITE)
            } else null
            t.elevation = if (i == sel) dpf(1) else 0f
        }
        choix.forEachIndexed { i, nom ->
            val t = TextView(this).apply {
                text = nom
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(encre)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dp(7), 0, dp(7))
                setOnClickListener {
                    peindre(i)
                    animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).withEndAction {
                        animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f))
                            .setDuration(200).start()
                    }.start()
                    change(i)
                }
            }
            cases += t
            barre.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        peindre(actuel)
        return barre
    }

    protected fun interrupteur(valeur: Boolean, change: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = valeur
        val etats = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(etats, intArrayOf(Color.WHITE, Color.WHITE))
        trackTintList = ColorStateList(etats,
            intArrayOf(vert, if (nuit) 0xFF39393D.toInt() else 0xFFE9E9EA.toInt()))
        trackTintMode = PorterDuff.Mode.SRC
        setOnCheckedChangeListener { v, b ->
            change(b)
            v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(90).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f))
                    .setDuration(200).start()
            }.start()
        }
    }

    protected fun pilule(t: String, couleur: Int, action: () -> Unit) = TextView(this).apply {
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

    protected fun boutonRond(icone: Int, couleur: Int, action: () -> Unit) = FrameLayout(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(couleur) }
        addView(ImageView(this@Base).apply {
            setImageResource(icone)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
        setOnClickListener {
            animate().scaleX(0f).scaleY(0f).setDuration(160).withEndAction { action() }.start()
        }
    }

    /** Bouton icône rond et discret (engrenage, retour...). */
    protected fun boutonIcone(icone: Int, action: (View) -> Unit) = FrameLayout(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(carte) }
        elevation = dpf(1)
        addView(ImageView(this@Base).apply {
            setImageResource(icone)
            imageTintList = ColorStateList.valueOf(bleu)
        }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        setOnClickListener { action(it) }
        effetAppui(this, 0.88f)
    }

    // ================================================================ animations

    /** Le bouton se tasse légèrement sous le doigt, puis rebondit. */
    protected fun effetAppui(v: View, echelle: Float) {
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

    protected fun rebond(v: View) {
        v.scaleX = 0.6f; v.scaleY = 0.6f
        v.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(4f))
            .setDuration(400).start()
    }

    /** Les blocs arrivent l'un après l'autre en glissant doucement. */
    protected fun animerEntree(page: LinearLayout) {
        for (i in 0 until page.childCount) {
            val v = page.getChildAt(i)
            v.alpha = 0f
            v.translationY = dpf(18)
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(35L * i).setDuration(360)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }
}
