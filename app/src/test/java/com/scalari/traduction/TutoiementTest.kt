package com.scalari.traduction

import org.junit.Assert.assertEquals
import org.junit.Test

class TutoiementTest {
    private fun v(entree: String, attendu: String) {
        val r = Tutoiement.appliquer(entree)
        println("$entree  →  $r")
        assertEquals(attendu, r)
    }

    @Test fun phrases() {
        v("Et qu'avez-vous pensé ? : b", "Et qu'as-tu pensé ? : b")
        v("Comment allez-vous ?", "Comment vas-tu ?")
        v("Vous êtes vraiment drôle", "Tu es vraiment drôle")
        v("Je vous aime bien", "Je t'aime bien")
        v("Je vous envoie la vidéo", "Je t'envoie la vidéo")
        v("Il vous dit bonjour", "Il te dit bonjour")
        v("C'est pour vous", "C'est pour toi")
        v("Que faites-vous maintenant ?", "Que fais-tu maintenant ?")
        v("Vous pouvez venir demain", "Tu peux venir demain")
        v("Vous les avez vus ?", "Tu les as vus ?")
        v("Voulez-vous que je vous montre la vidéo que j'ai faite ?", "Veux-tu que je te montre la vidéo que j'ai faite ?")
        v("Il est clair que vous savez très bien l'utiliser", "Il est clair que tu sais très bien l'utiliser")
        v("Vous parlez de votre vidéo", "Tu parles de ta vidéo")
        v("Merci pour vos messages, s'il vous plaît", "Merci pour tes messages, s'il te plaît")
        v("Vous aimeriez venir ?", "Tu aimerais venir ?")
        v("Bonjour, ça va ?", "Bonjour, ça va ?")
    }
}
