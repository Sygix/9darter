# Fléchettes Vocales

Application Android en français pour compter les scores au 501, au 301 et au Cricket. Le 501 et le 301 acceptent de un à quatre joueurs. Le Cricket se joue de deux à quatre.

## Jouer

1. Choisir le mode et saisir les noms. À plusieurs, cocher **Tirer au sort le premier joueur** pour faire commencer un joueur au hasard. Les autres suivent dans l’ordre saisi, en reprenant au début de la liste si nécessaire.
2. Toucher **Activer la voix** pour le premier téléchargement d’environ 61 Mo, puis autoriser le micro. Après la configuration, démarrer le mode vocal en touchant **Parler** ou en activant son démarrage automatique dans les réglages de la partie.
3. Dire par exemple « J’ai fait trois fois triple 20 ». L’app compte la volée, annonce le score et écoute le joueur suivant. Dire « Non, en fait j’ai fait soixante » remplace la dernière volée enregistrée. « Annule la dernière volée » revient au joueur précédent.

Tu peux aussi dire « Simon a fait double 20, 18 et triple 1 » quand Simon joue. En 501 ou 301, cette volée vaut 61 points. « Douze, treize, quatorze » donne 39 points. Si la première transcription est ambiguë, l’app peut réécouter la même prise de son et te demander de confirmer la volée récupérée. L’IA locale, si elle est activée, peut comparer deux lectures différentes.

Dis « On en est où ? » pour faire lire le tableau ou « Combien pour finir ? » pour entendre le reste et une sortie possible. En 301 ou 501, l’app annonce aussi le reste du joueur suivant et une combinaison quand il peut terminer en trois fléchettes, en tenant compte de l’option **Finir sur un double**.

Le mode vocal attend la prochaine volée, même après un silence prolongé. Il garde l’écran allumé pendant la partie lorsque l’app est au premier plan. Dire « On fait une pause » ou toucher **Pause vocale** suspend l’écoute et rétablit la mise en veille normale. L’option **Confirmer chaque volée parlée** demande une validation à voix haute avant chaque enregistrement.

### Compréhension IA facultative

Sur Android 64 bits, **IA locale** permet d’activer Qwen2.5 0.5B après un téléchargement d’environ 491 Mo. L’option est désactivée par défaut. Les phrases reconnues par le mode rapide sont traitées immédiatement. Quand une phrase de jeu est difficile à interpréter, le modèle local peut proposer la volée ou la correction à partir des nombres et des cibles entendus. Dis « Oui, c’est bien ça » pour enregistrer cette proposition.

Le modèle utilise la transcription de Whisper sur le téléphone. Le bouton **IA locale activée** permet de le désactiver à tout moment. [Modèle Qwen](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) · [llama.cpp](https://github.com/ggml-org/llama.cpp)

### Saisie et correction

**Saisir** ouvre le pavé de cibles. Pour entrer 61 points, touche **Double**, **20**, **18**, **Triple**, **1**. Le pavé revient au simple après chaque fléchette. Touche une case déjà remplie pour la remplacer, ou **Effacer** pour retirer une fléchette. En 301 et 501, **Total** permet de saisir directement les points avec les chiffres de 0 à 9.

**Vérifier la volée** affiche la proposition et la fait lire. Tu peux alors la valider, la corriger au pavé ou l’écarter. Pour modifier la dernière volée enregistrée pendant la partie, touche sa cellule dans l’historique puis **Corriger**. Après une victoire, **Annuler** permet de rejouer la dernière volée.

### Scanner la cible

Après les lancers, touche **Scanner la cible**. La première utilisation télécharge le modèle de vision (2,4 Mo). Prends une photo de face, bien éclairée, avec le 20 en haut. Centre toute la cible dans le carré central de l’image, anneau des doubles compris. Le traitement se fait sur le téléphone. La photo temporaire est supprimée en quittant le scanner.

Vérifie les repères avant de compter. Fais glisser un repère pour le déplacer, touche son score pour le retirer ou touche une pointe oubliée pour l’ajouter. Les pointes proches, les ombres et les fils de séparation peuvent fausser la détection. La photo ne donne pas la chronologie des lancers. Si l’ordre compte, notamment pour une sortie sur double, touche **Tout effacer** puis indique les pointes dans l’ordre. Le pavé permet aussi d’ajouter un raté.

Le modèle de détection [s_960.tflite d’Instadarts](https://github.com/Instadarts/instadarts/tree/a455d7f8c5c7df2b37f7d08fefac970ec9e74ea0/src/client/public/models) est téléchargé séparément, sans modification, depuis le dépôt de ses auteurs. [Licence AGPL-3.0-only](https://github.com/Instadarts/instadarts/blob/a455d7f8c5c7df2b37f7d08fefac970ec9e74ea0/LICENSE) · [LiteRT](https://ai.google.dev/edge/litert)

### Statistiques

**Stats** donne le bilan de la partie en cours par joueur. Le tableau détaille chaque tour, le cumul et la moyenne des points par volée validée. Un bust vaut zéro et entre dans la moyenne. Les moyennes de début et de fin utilisent jusqu’à trois volées. Les compteurs 100+ et 140+ incluent les volées à 180. Au Cricket, les marques de fermeture sont comptées séparément des points de surplus. Les corrections et annulations mettent les statistiques à jour.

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
