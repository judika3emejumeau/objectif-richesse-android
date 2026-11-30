# Objectif Richesse — application Android

Prototype Android natif écrit en Kotlin avec Jetpack Compose.

## Fonctionnalités de cette première version
- Écran d'accueil « Je veux devenir riche ».
- Présentation d'un rappel de gestion financière prudent.
- Définition et modification d'un objectif personnel.
- Sauvegarde locale de l'objectif sur le téléphone avec DataStore.
- Aucun compte, aucune connexion réseau, aucun faux solde ou revenu affiché.

## Générer l'APK
Le workflow GitHub Actions situé dans `.github/workflows/construire-apk.yml` compile un APK de test à chaque push sur `main`.

Le fichier produit est :
`app/build/outputs/apk/debug/app-debug.apk`

Sur GitHub : ouvrir l'onglet **Actions**, choisir le dernier workflow réussi, puis télécharger l'artefact **objectif-richesse-apk**.

Cet APK debug est destiné aux essais et à l'installation manuelle. Une version de publication nécessite une configuration de signature release dédiée.

## Environnement
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Gradle 8.9
- JDK 17
- Android SDK 35
- Android minimum : API 23 (Android 6.0)

## Identifiant
`com.objectifrichesse.app`
