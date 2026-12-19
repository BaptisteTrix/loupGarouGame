# Nuit de Loups

Application Android (Kotlin, Jetpack Compose) qui sert de maître du jeu pour une partie de Loup-Garou :
distribution secrète des cartes en se passant le téléphone, appel des rôles la nuit, votes le jour,
32 rôles et le Capitaine, sauvegarde automatique et annulation.

Fonctionne hors ligne, à partir d'Android 8.0, pour 5 joueurs ou plus.

## Télécharger

[NuitDeLoups.apk](https://github.com/BaptisteTrix/loupGarouGame/releases/download/latest/NuitDeLoups.apk),
recompilé à chaque envoi sur `main`. Ensuite, le bouton « Rechercher une mise à jour » de l'accueil suffit.

Les mises à jour exigent une signature fixe : le secret `KEYSTORE_BASE64` du dépôt contient la clé
(alias et mot de passe `nuitdeloups`), dont l'original reste hors du dépôt.

## Compiler

Il faut le SDK Android 35 et un JDK 17 à 22 (Gradle 8.9 ne démarre pas avec un JDK plus récent).
Ouvrir le dossier dans Android Studio, ou :

    ./gradlew testDebugUnitTest assembleDebug

L'APK est produit dans `app/build/outputs/apk/debug/`.
