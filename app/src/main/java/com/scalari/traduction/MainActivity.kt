package com.scalari.traduction

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Base() {

    private lateinit var badge: TextView
    private lateinit var sousTitreAcces: TextView
    private lateinit var carteApplis: LinearLayout
    private lateinit var carteConversations: LinearLayout
    private var saisieOuverte = false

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
        val page = nouvellePage()

        page.addView(enTete())

        page.addView(titreSection("Service"))
        val ligneAcces = ligne(R.drawable.ic_accessibility, bleu, "Autorisation de lecture",
            sousTitre = "", chevron = true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        sousTitreAcces = ligneAcces.findViewWithTag("sous")
        page.addView(carte(
            ligne(R.drawable.ic_power, vert, "Traduction",
                droite = interrupteur(Reglages.actif(this)) { Reglages.setActif(this, it); majBadge() }),
            ligneAcces
        ))

        page.addView(titreSection("Applications"))
        carteApplis = carteVide()
        page.addView(carteApplis)

        page.addView(titreSection("Conversations"))
        carteConversations = carteVide()
        page.addView(carteConversations)

        page.addView(titreSection("Mes réponses"))
        page.addView(carte(
            ligne(R.drawable.ic_keyboard, indigo, "Traduire ce que j'écris",
                sousTitre = "Dans la langue de la personne",
                droite = interrupteur(Reglages.ecrire(this)) { Reglages.setEcrire(this, it) })
        ))

        afficherPage(page)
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

    // ================================================================ en-tête

    private fun enTete(): View {
        val bloc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val rangee = FrameLayout(this)
        rangee.addView(grandTitre("Traduction"),
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        rangee.addView(boutonIcone(R.drawable.ic_settings) { v ->
            v.animate().rotationBy(90f).setDuration(300).start()
            startActivity(Intent(this, ParametresActivity::class.java))
            overridePendingTransition(R.anim.entree_droite, R.anim.sortie_gauche)
        }, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.END or Gravity.CENTER_VERTICAL))
        bloc.addView(rangee, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(12)
        })

        badge = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(12), dp(5), dp(12), dp(5))
        }
        bloc.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            topMargin = dp(6); marginStart = dp(4)
        })
        return bloc
    }

    private fun majBadge() {
        val acces = serviceActive()
        val enMarche = acces && Reglages.actif(this)
        val (texte, couleur) = when {
            !acces -> "●  Autorisation à donner" to orange
            !enMarche -> "●  En pause" to grisTuile
            else -> "●  Active" to vert
        }
        badge.text = texte
        badge.setTextColor(couleur)
        badge.background = GradientDrawable().apply {
            cornerRadius = dpf(14)
            setColor(Color.argb(38, Color.red(couleur), Color.green(couleur), Color.blue(couleur)))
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
            lignes += ligneAppli(a.icone, a.nom, droite = boutonRond(R.drawable.ic_remove, rouge) {
                Reglages.retirerAppli(this, p)
                dessinerApplis()
            })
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
        val contenu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val boite = AlertDialog.Builder(this)
            .setTitle("Ajouter une application")
            .setView(ScrollView(this).apply { addView(contenu) })
            .setNegativeButton("Fermer", null)
            .create()
        contenu.addView(TextView(this).apply {
            text = "Les applis de banque, paiement, santé, administration et mots de passe ne sont jamais proposées."
            textSize = 13f
            setTextColor(gris)
            setPadding(dp(20), dp(4), dp(20), dp(8))
        })
        for (a in liste) {
            contenu.addView(ligneAppli(a.icone, a.nom) {
                Reglages.ajouterAppli(this, a.paquet)
                boite.dismiss()
                dessinerApplis()
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        boite.window?.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dpf(18); setColor(carte)
        })
        boite.show()
    }

    // ================================================================ conversations

    private fun dessinerConversations() {
        val lignes = ArrayList<View>()

        lignes += ligne(R.drawable.ic_chat, orange, "Choisir une conversation",
            sousTitre = "Dans l'appli, sans rien taper", chevron = true,
            couleurTitre = bleu) { choisirConversation() }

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
            droite = interrupteur(Reglages.toutes(this)) { Reglages.setToutes(this, it) })

        remplirCarte(carteConversations, lignes)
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
            background = ColorDrawable(Color.TRANSPARENT)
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

    private fun choisirConversation() {
        if (!serviceActive()) {
            Toast.makeText(this, "Accordez d'abord l'autorisation de lecture", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val applis = Reglages.applis(this).mapNotNull { infosAppli(it) }
        when (applis.size) {
            0 -> { Toast.makeText(this, "Ajoutez d'abord une application", Toast.LENGTH_SHORT).show(); choisirAppli() }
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
