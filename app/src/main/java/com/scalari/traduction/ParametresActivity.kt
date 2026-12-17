package com.scalari.traduction

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import java.net.HttpURLConnection
import java.net.URL

/** Écran « Paramètres » : démarrage, langues, mises à jour, projet, confidentialité. */
class ParametresActivity : Base() {

    companion object {
        private const val DEPOT = "https://github.com/scalariapp-byte/App-de-traduction"
        private const val APK = "$DEPOT/raw/apk/Traduction-Snap.apk"
        private const val VERSION_EN_LIGNE =
            "https://raw.githubusercontent.com/scalariapp-byte/App-de-traduction/apk/VERSION.txt"
    }

    private lateinit var listeLangues: LinearLayout
    private lateinit var sousTitreLangues: TextView
    private lateinit var chevronLangues: ImageView
    private var languesOuvertes = false

    private lateinit var sousTitreMaj: TextView
    private lateinit var iconeMaj: ImageView
    private var majDisponible = false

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = nouvellePage()

        // ---- Barre du haut : retour + grand titre
        val barre = FrameLayout(this)
        barre.addView(boutonIcone(R.drawable.ic_back) { fermer() },
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.START or Gravity.CENTER_VERTICAL))
        page.addView(barre, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        page.addView(grandTitre("Paramètres"))

        // ---- Apparence
        page.addView(titreSection("Apparence"))
        val apparence = carteVide()
        apparence.addView(selecteur(listOf("Automatique", "Clair", "Sombre"), Reglages.theme(this)) { t ->
            Reglages.setTheme(this, t)
            window.decorView.postDelayed({ recreate() }, 180)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(12), dp(12), dp(12), dp(12))
        })
        page.addView(apparence)

        // ---- Mode
        page.addView(titreSection("Comment traduire"))
        val mode = carteVide()
        mode.addView(selecteur(listOf("Appui long", "Par-dessus"), if (Reglages.mode(this) == 1) 0 else 1) { i ->
            Reglages.setMode(this, if (i == 0) 1 else 0)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(12), dp(12), dp(12), dp(4))
        })
        mode.addView(texteAide("Appui long : restez appuyé sur un message, puis touchez « Traduire » en bas. Par-dessus : tout est traduit automatiquement.").apply {
            setPadding(dp(16), dp(4), dp(16), dp(12))
        })
        page.addView(mode)

        // ---- Traduction
        page.addView(titreSection("Traduction"))
        page.addView(carte(
            ligne(R.drawable.ic_keyboard, indigo, "Traduire ce que j'écris",
                sousTitre = "Bouton au-dessus du clavier",
                droite = interrupteur(Reglages.ecrire(this)) { Reglages.setEcrire(this, it) }),
            ligne(R.drawable.ic_translate, turquoise, "Langue de mes messages",
                sousTitre = nomLangueReponse(), chevron = true) { choisirLangueReponse() }
                .also { ligneLangueReponse = it },
            ligne(R.drawable.ic_public, violet, "Toutes les conversations",
                sousTitre = "Sans avoir à les choisir",
                droite = interrupteur(Reglages.toutes(this)) { Reglages.setToutes(this, it) })
        ))

        // ---- Général
        page.addView(titreSection("Général"))
        page.addView(carte(
            ligne(R.drawable.ic_power, vert, "Lancer au démarrage du téléphone",
                sousTitre = "Sinon, attend que vous ouvriez l'appli",
                droite = interrupteur(Reglages.demarrage(this)) { Reglages.setDemarrage(this, it) })
        ))

        // ---- Langues (bloc qui se déroule)
        page.addView(titreSection("Langues"))
        val carteLangues = carteVide()
        val enTeteLangues = ligne(R.drawable.ic_translate, turquoise, "Langues téléchargées",
            sousTitre = "", chevron = true) { basculerLangues() }
        sousTitreLangues = enTeteLangues.findViewWithTag("sous")
        chevronLangues = enTeteLangues.findViewWithTag("chevron")
        listeLangues = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        carteLangues.addView(enTeteLangues, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        carteLangues.addView(listeLangues, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        page.addView(carteLangues)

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
        page.addView(carteDeroulante(R.drawable.ic_lock, grisTuile,
            "Vos messages restent sur le téléphone", null) {
            listOf(texteAide("Seules les applis que vous avez choisies sont lues. La traduction se fait dans le téléphone, sans Internet, une fois la langue téléchargée."))
        })
        page.addView(espace())
        page.addView(carteDeroulante(R.drawable.ic_shield, vert,
            "Applis protégées", null) {
            listOf(texteAide("Banque, paiement, santé (Doctolib, Ameli…), impôts et administration, mots de passe et réglages du téléphone ne sont jamais lus, même si vous essayez de les ajouter."))
        })

        // ---- Aide
        page.addView(titreSection("Aide"))
        page.addView(carteDeroulante(R.drawable.ic_help, orange, "« Paramètre restreint »", null) {
            listOf(
                texteAide("Si Android bloque l'autorisation de lecture : ouvrez les infos de l'appli, touchez ⋮ en haut à droite, puis « Autoriser les paramètres restreints »."),
                ligne(R.drawable.ic_info, grisTuile, "Infos de l'application", chevron = true) {
                    startActivity(android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }
            )
        })
        page.addView(espace())
        page.addView(carteDeroulante(R.drawable.ic_chat, orange, "Choisir une conversation", null) {
            listOf(texteAide("Touchez « Choisir une conversation », ouvrez-la dans l'appli, puis touchez la bulle bleue « Ajouter » en bas de l'écran."))
        })
        page.addView(espace())
        page.addView(carteDeroulante(R.drawable.ic_power, orange, "Bouton dans les réglages rapides", null) {
            listOf(texteAide("Faites glisser le haut de l'écran vers le bas, touchez le crayon (modifier), et ajoutez la tuile « Traduction ». Un appui la coupe ou la rallume, un appui long ouvre l'appli."))
        })

        afficherPage(page)
    }

    private var ligneLangueReponse: LinearLayout? = null

    private fun nomLangueReponse(): String {
        val code = Reglages.langueReponse(this)
        return langues.firstOrNull { it.first == code }?.second ?: "Celle de la personne"
    }

    private fun choisirLangueReponse() {
        val noms = arrayOf("Celle de la personne") + langues.map { it.second }
        val codes = arrayOf("") + langues.map { it.first }
        val actuel = codes.indexOf(Reglages.langueReponse(this)).coerceAtLeast(0)
        val boite = AlertDialog.Builder(this)
            .setTitle("Langue de mes messages")
            .setSingleChoiceItems(noms, actuel) { d, i ->
                Reglages.setLangueReponse(this, codes[i])
                ligneLangueReponse?.findViewWithTag<TextView>("sous")?.text = nomLangueReponse()
                d.dismiss()
            }
            .setNegativeButton("Annuler", null)
            .create()
        boite.setCanceledOnTouchOutside(true)
        boite.show()
    }

    private fun espace() = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(10))
    }

    override fun onResume() {
        super.onResume()
        afficherLangues()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        fermer()
    }

    private fun fermer() {
        finish()
        overridePendingTransition(R.anim.entree_gauche, R.anim.sortie_droite)
    }

    // ================================================================ langues

    private fun basculerLangues() {
        languesOuvertes = !languesOuvertes
        listeLangues.visibility = if (languesOuvertes) View.VISIBLE else View.GONE
        chevronLangues.animate().rotation(if (languesOuvertes) 90f else 0f).setDuration(220).start()
        if (languesOuvertes) {
            for (i in 0 until listeLangues.childCount) {
                val v = listeLangues.getChildAt(i)
                v.alpha = 0f
                v.animate().alpha(1f).setStartDelay(15L * i).setDuration(200).start()
            }
        }
    }

    private fun modele(code: String) = TranslateRemoteModel.Builder(code).build()

    private fun afficherLangues() {
        gestionnaire.getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { modeles -> dessinerLangues(modeles.map { it.language }.toSet()) }
            .addOnFailureListener { dessinerLangues(emptySet()) }
    }

    private fun dessinerLangues(presentes: Set<String>) {
        val pretes = langues.filter { it.first in presentes }.map { it.second }
        sousTitreLangues.text = when {
            pretes.isEmpty() -> "Aucune · environ 30 Mo par langue"
            pretes.size <= 3 -> pretes.joinToString(", ")
            else -> "${pretes.size} langues prêtes"
        }

        listeLangues.removeAllViews()
        for ((code, nom) in langues) {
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
                code in presentes -> "Prête · touchez pour supprimer"
                else -> null
            }
            listeLangues.addView(separateur(),
                LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(58) })
            listeLangues.addView(
                ligne(R.drawable.ic_translate, turquoise, nom, sousTitre = sous, droite = droite,
                    clic = if (code in presentes) ({ confirmerSuppression(code, nom) }) else null),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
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

    // ================================================================ mises à jour

    private fun versionInstallee(): Pair<String, Long> {
        val info = packageManager.getPackageInfo(packageName, 0)
        return (info.versionName ?: "?") to info.longVersionCode
    }

    private fun rechercherMaj() {
        if (majDisponible) { ouvrir(APK); return }
        sousTitreMaj.text = "Recherche…"
        sousTitreMaj.setTextColor(gris)
        iconeMaj.animate().rotationBy(720f).setDuration(1400)
            .setInterpolator(LinearInterpolator()).start()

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
}
