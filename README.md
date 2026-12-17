# Traduction Snap

Appli Android qui traduit en français, par-dessus Snapchat, les messages des conversations choisies.

## Installer

1. Sur le téléphone, ouvrez ce lien : https://github.com/scalariapp-byte/App-de-traduction/raw/apk/Traduction-Snap.apk
2. Le fichier se télécharge. Ouvrez-le et installez (autorisez « sources inconnues » si demandé).
3. Ouvrez l'appli et suivez les étapes à l'écran : activer le service d'accessibilité, puis ajouter le nom des conversations.

## Comment ça marche

- Un service d'accessibilité lit le texte affiché dans Snapchat (rien n'est modifié dans Snapchat).
- ML Kit de Google reconnaît la langue et traduit, directement sur le téléphone.
- La traduction est dessinée exactement par-dessus chaque message.

Chaque envoi sur `main` reconstruit l'APK automatiquement (onglet Actions) et publie une nouvelle version.
