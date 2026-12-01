# ASCENSION — application Android

Application Android native écrite en Kotlin avec Jetpack Compose.

## Fonctionnalités
- Réflexion quotidienne et bibliothèque consultable.
- Favoris et journal personnel conservés localement avec DataStore.
- Thème clair, sombre ou système.
- Rappels quotidiens avec son système ou fichier audio personnel.
- Choix de l'heure et test de la sonnerie.
- Vérification et téléchargement des mises à jour.

## Génération
Le workflow GitHub Actions compile l'APK de test sur les branches et publie les versions signées à partir des branches `release/*` ou des tags `v*`.

Identifiant Android conservé pour permettre les mises à jour sans désinstallation :
`com.objectifrichesse.app`

## Environnement
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Gradle 8.9
- JDK 17
- Android SDK 35
- Android minimum : API 23 (Android 6.0)
