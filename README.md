# Fléchettes Vocales

Application Android en français pour compter les scores au 501, au 301 et au Cricket. Le 501 et le 301 acceptent de un à quatre joueurs. Le Cricket se joue de deux à quatre.

## Jouer

1. Choisir le mode, saisir les noms et commencer la partie.
2. Annoncer la volée à l’ouverture du micro, ou toucher **Dicter**. **Saisir** permet de passer au clavier.
3. Écouter la volée annoncée, puis dire **« valider »** ou **« corriger »**. L’app confirme le score à voix haute et passe au joueur suivant. Les boutons **Valider**, **Valider à la voix** et **Corriger** restent disponibles.

Dis **« annonce les scores »** quand le micro est ouvert ou touche **Écouter les scores** pour faire lire le tableau. Tu peux dire **« répète »** pendant la validation ou **« stop »** pour suspendre la dictée. L’ouverture du micro entre les volées se règle à la création d’une partie.

Toucher une cellule de l’historique permet de revoir le détail d’une volée. **Annuler** corrige la dernière.

| Mode | Exemple de dictée | Exemple au clavier |
| --- | --- | --- |
| 501 ou 301, total de la volée | « Cent quarante » | `140` |
| 501 ou 301, cibles dans l’ordre | « Triple vingt, double seize » | `T20 D16` |
| Cricket, cibles dans l’ordre | « Triple vingt, double seize, bull » | `T20 D16 B` |
| Volée manquée | « Zéro » | `0` |

`S` signifie simple, `D` double et `T` triple. `B` vaut un bull extérieur et `DB` le bull intérieur. Il est possible de saisir jusqu’à trois fléchettes par volée.

Le 301 et le 501 démarrent en départ direct, avec sortie sur zéro. L’option **Finir sur un double** exige le détail des fléchettes pour une volée qui peut terminer la partie. Le Cricket compte les cibles du 15 au 20 et le bull. Trois marques ferment une cible. Les marques supplémentaires donnent des points tant qu’un adversaire n’a pas fermé la cible. La victoire exige de fermer toutes les cibles et d’avoir au moins autant de points que chaque adversaire.

La partie et son historique sont sauvegardés sur l’appareil. Commencer une nouvelle partie remplace la précédente. La dictée et les annonces utilisent la reconnaissance vocale et la synthèse vocale d’Android en français. Leur disponibilité dépend des services installés sur l’appareil. [Reconnaissance vocale Android](https://developer.android.com/reference/android/speech/RecognizerIntent) · [Synthèse vocale Android](https://developer.android.com/reference/android/speech/tts/TextToSpeech).

## Compiler

Android 8.0 ou plus récent pour installer l’APK. Pour compiler, utiliser un JDK 17 ou 21, le SDK Android 35 et les outils de build 34.0.0. Configurer le SDK via Android Studio ou `ANDROID_HOME`.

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
