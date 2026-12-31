# Fléchettes Vocales

Application Android en français pour compter les scores au 501, au 301 et au Cricket. Le 501 et le 301 acceptent de un à quatre joueurs. Le Cricket se joue de deux à quatre.

## Jouer

1. Choisir le mode, saisir les noms et commencer la partie.
2. Toucher **Activer la voix** pour le premier téléchargement d’environ 61 Mo, puis autoriser le micro. Après la configuration, le micro s’ouvre selon le réglage de la partie ou en touchant **Parler**. **Saisir** permet de passer au clavier.
3. Dire par exemple « J’ai fait soixante-dix-huit sur cette volée ». L’app relit le score. Répondre « Oui, c’est bien ça » pour le valider, ou « Non, en fait j’ai fait soixante » pour modifier la volée avant de la valider.

Dis « On en est où ? » quand le micro est ouvert ou touche **Écouter les scores** pour faire lire le tableau. Tu peux demander de répéter ou dire « On fait une pause » pour arrêter l’écoute. L’ouverture du micro entre les volées se règle à la création d’une partie.

Toucher une cellule de l’historique permet de revoir le détail d’une volée. **Annuler** corrige la dernière.

| Mode | Exemple de dictée | Exemple au clavier |
| --- | --- | --- |
| 501 ou 301, total de la volée | « Cent quarante » | `140` |
| 501 ou 301, cibles dans l’ordre | « Triple vingt, double seize » | `T20 D16` |
| Cricket, cibles dans l’ordre | « Triple vingt, double seize, bull » | `T20 D16 B` |
| Volée manquée | « Zéro » | `0` |

`S` signifie simple, `D` double et `T` triple. `B` vaut un bull extérieur et `DB` le bull intérieur. Il est possible de saisir jusqu’à trois fléchettes par volée.

Le 301 et le 501 démarrent en départ direct, avec sortie sur zéro. L’option **Finir sur un double** exige le détail des fléchettes pour une volée qui peut terminer la partie. Le Cricket compte les cibles du 15 au 20 et le bull. Trois marques ferment une cible. Les marques supplémentaires donnent des points tant qu’un adversaire n’a pas fermé la cible. La victoire exige de fermer toutes les cibles et d’avoir au moins autant de points que chaque adversaire.

La partie et son historique sont sauvegardés sur l’appareil. Commencer une nouvelle partie remplace la précédente. La reconnaissance utilise Whisper Base multilingue et la détection de parole Silero, tous deux exécutés sur le téléphone. La connexion est nécessaire pour télécharger les modèles. L’audio du micro reste en mémoire pendant la transcription puis est libéré. Les annonces restent prises en charge par la synthèse vocale Android. [whisper.cpp](https://github.com/ggml-org/whisper.cpp) · [Silero VAD](https://github.com/snakers4/silero-vad) · [Synthèse vocale Android](https://developer.android.com/reference/android/speech/tts/TextToSpeech).

## Compiler

Android 8.0 ou plus récent pour installer l’APK sur ARM 64 bits, ARMv7 ou x86-64. Pour compiler, utiliser un JDK 17 ou 21, le SDK Android 35, les outils de build 34.0.0, le NDK 28.2.13676358 et CMake 3.22.1. Configurer le SDK via Android Studio ou `ANDROID_HOME`. CMake télécharge la version épinglée de whisper.cpp à la première compilation.

```sh
./gradlew :app:assembleDebug
./scripts/verifier-scores.sh
```

Android Studio peut ouvrir la racine du dépôt. Le projet est aussi compilable avec le wrapper Gradle sous Linux, macOS et Windows.

Pour signer une release avec votre propre clé PKCS#12, configurer `DARTS_KEYSTORE` avec le chemin absolu de la clé, et `DARTS_STORE_PASSWORD` avec son mot de passe. L’alias attendu est `flechettes`.

```sh
./gradlew :app:assembleRelease
```

L’APK est produit dans `app/build/outputs/apk/release/`. Pour permettre une mise à jour par-dessus une installation existante, conserver et réutiliser sa clé de signature.
