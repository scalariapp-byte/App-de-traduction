package com.scalari.traduction

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel

class MainActivity : Activity() {

    private lateinit var etat: TextView
    private lateinit var liste: LinearLayout
    private lateinit var listeLangues: LinearLayout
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        page.addView(TextView(this).apply {
            text = "Traduction Snap"
            textSize = 26f
        })
        page.addView(texte("Traduit en français, directement par-dessus Snapchat, les messages des conversations que vous choisissez. Tout reste sur le téléphone."))

        // --- 1. Activation
        page.addView(titre("1. Activer le service"))
        etat = TextView(this).apply { textSize = 16f; setPadding(0, dp(4), 0, dp(8)) }
        page.addView(etat)
        page.addView(bouton("Ouvrir les réglages d'accessibilité") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        page.addView(texte("Dans la liste, touchez « Traduction Snap » (parfois sous « Applications téléchargées »), puis activez-le.\n\nSi Android affiche « Paramètre restreint » : touchez le bouton ci-dessous, puis les trois points en haut à droite, et « Autoriser les paramètres restreints ». Ensuite, recommencez."))
        page.addView(bouton("Infos de l'application") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        })

        // --- 2. Conversations
        page.addView(titre("2. Conversations à traduire"))
        page.addView(texte("Écrivez le nom de la personne exactement comme il apparaît en haut de la conversation dans Snapchat."))

        val saisie = EditText(this).apply {
            hint = "Nom de la conversation"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        page.addView(saisie, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        page.addView(bouton("Ajouter") {
            Reglages.ajouterConversation(this, saisie.text.toString())
            saisie.setText("")
            afficherListe()
        })

        liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(liste)

        page.addView(Switch(this).apply {
            text = "Traduire TOUTES les conversations"
            textSize = 16f
            isChecked = Reglages.toutes(this@MainActivity)
            setPadding(0, dp(16), 0, dp(8))
            setOnCheckedChangeListener { _, v -> Reglages.setToutes(this@MainActivity, v) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        page.addView(Switch(this).apply {
            text = "Traduction en marche"
            textSize = 16f
            isChecked = Reglages.actif(this@MainActivity)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, v -> Reglages.setActif(this@MainActivity, v) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // --- 3. Langues
        page.addView(titre("3. Langues"))
        page.addView(texte("Téléchargez ici les langues de vos conversations, une fois pour toutes (environ 30 Mo chacune, de préférence en Wi-Fi). Le français est inclus d'office. Une langue non téléchargée se télécharge aussi toute seule dans Snapchat, mais ça prend quelques secondes."))
        listeLangues = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(listeLangues)

        page.addView(titre("Bon à savoir"))
        page.addView(texte("• La première fois qu'une langue apparaît, le téléphone télécharge son dictionnaire (environ 30 Mo). Restez connecté à Internet quelques secondes.\n• Les messages déjà en français ne sont pas touchés.\n• Pendant que vous faites défiler, la traduction disparaît un instant puis revient.\n• Sur Xiaomi/Poco, si ça s'arrête tout seul : Infos de l'application → Économie de batterie → « Pas de restrictions »."))

        setContentView(ScrollView(this).apply { addView(page) })
    }

    override fun onResume() {
        super.onResume()
        val actif = serviceActive()
        etat.text = if (actif) "✅ Service activé" else "❌ Service désactivé"
        afficherListe()
        afficherLangues()
    }

    private fun modele(code: String) = TranslateRemoteModel.Builder(code).build()

    private fun afficherLangues() {
        gestionnaire.getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { modeles ->
                val presentes = modeles.map { it.language }.toSet()
                dessinerLangues(presentes)
            }
            .addOnFailureListener { dessinerLangues(emptySet()) }
    }

    private fun dessinerLangues(presentes: Set<String>) {
        listeLangues.removeAllViews()
        for ((code, nom) in langues) {
            val ligne = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2), 0, dp(2))
            }
            val etatLangue = when {
                code in enTelechargement -> "⏳ Téléchargement…"
                code in presentes -> "✅ Prête"
                else -> "Pas téléchargée"
            }
            ligne.addView(TextView(this).apply {
                text = "$nom\n$etatLangue"
                textSize = 16f
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

            if (code !in enTelechargement) {
                if (code in presentes) {
                    ligne.addView(bouton("Supprimer") {
                        gestionnaire.deleteDownloadedModel(modele(code))
                            .addOnCompleteListener { afficherLangues() }
                    })
                } else {
                    ligne.addView(bouton("Télécharger") { telecharger(code, nom) })
                }
            }
            listeLangues.addView(ligne)
        }
    }

    private fun telecharger(code: String, nom: String) {
        enTelechargement.add(code)
        afficherLangues()
        gestionnaire.download(modele(code), DownloadConditions.Builder().build())
            .addOnSuccessListener {
                enTelechargement.remove(code)
                Toast.makeText(this, "$nom : prête !", Toast.LENGTH_SHORT).show()
                afficherLangues()
            }
            .addOnFailureListener {
                enTelechargement.remove(code)
                Toast.makeText(this, "$nom : échec du téléchargement. Vérifiez Internet.", Toast.LENGTH_LONG).show()
                afficherLangues()
            }
    }

    private fun afficherListe() {
        liste.removeAllViews()
        val noms = Reglages.conversations(this).sortedBy { it.lowercase() }
        if (noms.isEmpty()) {
            liste.addView(texte("(aucune conversation pour l'instant)"))
        }
        for (nom in noms) {
            val ligne = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            ligne.addView(TextView(this).apply { text = nom; textSize = 17f },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            ligne.addView(Button(this).apply {
                text = "Retirer"
                setOnClickListener {
                    Reglages.retirerConversation(this@MainActivity, nom)
                    afficherListe()
                }
            })
            liste.addView(ligne)
        }
    }

    private fun serviceActive(): Boolean {
        val attendu = ComponentName(this, TraductionService::class.java).flattenToString()
        val actifs = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return actifs.split(':').any { it.equals(attendu, ignoreCase = true) }
    }

    private fun titre(t: String) = TextView(this).apply {
        text = t; textSize = 20f; setPadding(0, dp(24), 0, dp(6))
    }

    private fun texte(t: String) = TextView(this).apply {
        text = t; textSize = 15f; setPadding(0, dp(4), 0, dp(4))
    }

    private fun bouton(t: String, action: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setOnClickListener { action() }
    }
}
