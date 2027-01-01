# Fléchettes Vocales

Application Android en français pour compter les scores au 501, au 301 et au Cricket. Le 501 et le 301 acceptent de un à quatre joueurs. Le Cricket se joue de deux à quatre.

## Jouer

1. Choisir le mode, saisir les noms et commencer la partie.
2. Toucher **Activer la voix** pour le premier téléchargement d’environ 61 Mo, puis autoriser le micro. Après la configuration, démarrer le mode vocal en touchant **Parler** ou en activant son démarrage automatique dans les réglages de la partie.
3. Dire par exemple « J’ai fait trois fois triple 20 ». L’app compte la volée, annonce le score et écoute le joueur suivant. Dire « Non, en fait j’ai fait soixante » remplace la dernière volée enregistrée. « Annule la dernière volée » revient au joueur précédent.

Tu peux aussi dire « Simon a fait double 20, 18 et triple 1 » quand Simon joue. En 501 ou 301, cette volée vaut 61 points. « Douze, treize, quatorze » donne 39 points. Si la première transcription est ambiguë, l’app peut réécouter la même prise de son et te demander de confirmer la volée récupérée. L’IA locale, si elle est activée, peut comparer deux lectures différentes.

Dis « On en est où ? » pour faire lire le tableau ou « Combien pour finir ? » pour entendre le reste et une sortie possible. En 301 ou 501, l’app annonce aussi le reste du joueur suivant et une combinaison quand il peut terminer en trois fléchettes, en tenant compte de l’option **Finir sur un double**.

Le mode vocal attend la prochaine volée, même après un silence prolongé. Il garde l’écran allumé pendant la partie lorsque l’app est au premier plan. Dire « On fait une pause » ou toucher **Pause vocale** suspend l’écoute et rétablit la mise en veille normale. **Saisir** permet de passer au clavier. L’option **Confirmer chaque volée parlée** demande une validation à voix haute avant chaque enregistrement.

### Compréhension IA facultative

Sur Android 64 bits, **IA locale** permet d’activer Qwen2.5 0.5B après un téléchargement d’environ 491 Mo. L’option est désactivée par défaut. Les phrases reconnues par le mode rapide sont traitées immédiatement. Quand une phrase de jeu est difficile à interpréter, le modèle local peut proposer la volée ou la correction à partir des nombres et des cibles entendus. Dis « Oui, c’est bien ça » pour enregistrer cette proposition.

Le modèle utilise la transcription de Whisper sur le téléphone. Le bouton **IA locale activée** permet de le désactiver à tout moment. [Modèle Qwen](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) · [llama.cpp](https://github.com/ggml-org/llama.cpp)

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

Android 8.0 ou plus récent pour installer l’APK sur ARM 64 bits, ARMv7 ou x86-64. Pour compiler, utiliser un JDK 17 ou 21, le SDK Android 35, les outils de build 34.0.0, le NDK 28.2.13676358 et CMake 3.22.1. Configurer le SDK via Android Studio ou `ANDROID_HOME`. CMake télécharge les versions épinglées de whisper.cpp et llama.cpp à la première compilation.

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
