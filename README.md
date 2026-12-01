# Réveil EcoleDirecte — Android

Application Android autonome : elle lit l'emploi du temps **EcoleDirecte**, calcule
l'heure de réveil (préparation + trajet + marge, ou **train SNCF**) et programme une
**alarme système**. Pas besoin de PC, pas besoin de garder une page ouverte : l'alarme
sonne même écran verrouillé et application fermée.

```
réveil = début du premier cours − préparation − trajet − marge
réveil = départ du train − accès à la gare − préparation − marge
```

## Installer

1. Sur le téléphone, ouvre **<https://github.com/louskyfly/reveil-ecoledirecte-android/releases>**
   et télécharge le fichier `ReveilEcoleDirecte-1.2.apk`.
   (Si GitHub affiche un avertissement, choisis « Télécharger quand même ».)
2. Ouvre le fichier téléchargé. Android demande d'autoriser l'installation depuis
   Chrome ou Files : accepte.
3. Lance **Réveil EcoleDirecte**.

L'application démarre en **mode démo** (emploi du temps fictif) pour tester l'alarme
immédiatement.

## Connecter EcoleDirecte

1. Touche **Compte**.
2. Saisis l'identifiant (parfois l'adresse e-mail) et le mot de passe.
3. Si EcoleDirecte demande une question de sécurité (2FA), choisis la réponse.
   L'appareil est mémorisé pour les prochaines connexions.
4. L'emploi du temps se charge et le réveil se programme.

Les identifiants sont stockés **sur le téléphone**, chiffrés par le Keystore Android.
« Se déconnecter » les efface.

## Train SNCF

1. Carte **« Train SNCF »** → active l'interrupteur.
2. **« Gare de départ »** et **« Gare d'arrivée »** : cherche le nom, choisis la gare.
3. **« Horaires SNCF »** : télécharge les horaires théoriques (≈14 Mo, Wi-Fi conseillé,
   couvre 14 jours). Ils sont filtrés pour tes deux gares.
4. **« Choisir mon train »** : l'app liste les trains du jour avec « OK » ou « trop tard »
   selon l'heure du premier cours.

Le réveil est alors calculé sur le train :

```
réveil = départ du train − accès à la gare − préparation − marge
```

« Gare → école » sert à vérifier que le train arrive avant le premier cours.

Par défaut, l'app choisit **le dernier train qui arrive encore à l'heure** :

- cours à 08:00 → train de 07:10 ;
- cours à 09:00 → train de 08:06.

Tu peux imposer un train pour un jour donné avec **« Choisir mon train »** ;
**« Choix automatique »** revient à la sélection automatique. **« Saisir »** ajoute un
train à la main (si ta gare n'est pas dans le fichier ou si tu connais tes horaires).

Les départs, retards et suppressions sont actualisés toutes les 30 minutes via l'API
**Train Nomade**. Si le train est annulé, l'app choisit un autre train compatible ou
retombe sur le calcul basé sur le cours.

> Données SNCF (ODbL), via [Train Nomade](https://trainnomade.fr/api/). L'app ne remplace
> pas l'affichage en gare : vérifie toujours sur SNCF Connect avant de partir.

## Sonnerie, volume et mode vibreur

- **Volume de l'alarme** : un curseur dans l'app. Au moment de sonner, l'app applique
  ce volume au canal **alarme** d'Android, même si le téléphone est en **vibreur** ou en
  **silencieux**, puis restaure ton réglage après l'arrêt.
- **Mode vibreur / silencieux** : les alarmes utilisent un canal séparé de la sonnerie.
  L'app force le volume d'alarme choisi au réveil ; vérifie tout de même que le téléphone
  n'est pas en « Ne pas déranger » total.
- **Ne pas déranger** : autorise les alarmes dans les réglages DND (c'est le cas par
  défaut).
- **Sonnerie** : « Choisir » → sonnerie système **ou** fichier audio (MP3, M4A, OGG…).
  Le fichier reste sur le téléphone et l'autorisation est conservée après redémarrage.
- **Spotify** : un titre Spotify **ne peut pas** servir de sonnerie. Les morceaux sont
  protégés par DRM et l'API Spotify ne permet pas à une application tierce de les jouer
  comme alarme. L'intégration Spotify existe uniquement dans l'application **Horloge de
  Google**. Pour utiliser un morceau dans cette app, il faut un fichier audio que tu
  possèdes : « Choisir » → « Fichier audio ».

## Autorisations à donner (une fois)

Sur l'écran principal, la carte « Pour que le réveil sonne » indique ce qui manque :

| Autorisation | Pourquoi |
| --- | --- |
| Notifications | Afficher l'écran de réveil et le bouton Arrêter |
| Alarmes et rappels exacts | Sonner à la minute prévue (Android 12+) |
| Plein écran | Ouvrir l'écran de réveil par-dessus le verrouillage (Android 14+) |
| Batterie sans restriction | Empêcher le système de tuer l'alarme |

Sur **Xiaomi, Redmi, OPPO, Realme, vivo, Samsung**, autorise aussi le **démarrage
automatique** de l'application dans les réglages du constructeur.

Garde le téléphone **branché** la nuit et vérifie que le **volume des alarmes** n'est pas
à zéro. L'app utilise la sonnerie d'alarme choisie dans Android (ou une sonnerie
sélectionnée dans l'app).

## Fonctionnement

- **Alarme système** : `AlarmManager.setAlarmClock`, exacte, avec l'icône d'alarme du
  système. Elle fonctionne en veille (Doze) et après un redémarrage.
- **Service au premier plan** : joue la sonnerie en boucle (volume progressif), fait
  vibrer, tient un wake-lock et affiche une notification plein écran.
- **Écran de réveil** : heure, matière, salle, bouton **Arrêter** et **Répéter X min**.
- **Train SNCF** : gares, horaires 14 jours, choix du train, retards/suppressions en
  direct ; le réveil part du train quand il est activé.
- **Mise à jour nocturne** : un `WorkManager` recharge l'emploi du temps et les trains
  toutes les 30 minutes (et au démarrage). Si un cours est annulé ou déplacé, l'alarme
  est reprogrammée.
- **Hors ligne** : le dernier emploi du temps est conservé ; l'alarme reste programmée
  même sans réseau.
- **Après redémarrage** : l'alarme est reprogrammée automatiquement.

## Limites

- **Forcer l'arrêt** de l'app (Réglages → Applis → Forcer l'arrêt) annule les alarmes.
- Certains constructeurs tuent les services malgré tout : autorise le démarrage
  automatique et désactive l'optimisation de batterie.
- Le mode **Ne pas déranger** doit autoriser les alarmes (c'est le cas par défaut).
- L'API EcoleDirecte est non officielle : si le format change, l'app affiche l'erreur
  et continue avec le cache.
- Application **hors Play Store** (installation manuelle), car `USE_EXACT_ALARM` est
  réservé aux réveils.

## Compiler

Prérequis : JDK 17, Android SDK 34 (plateforme + build-tools), Gradle 8.7 (le wrapper
est fourni).

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

L'APK est produit dans `app/build/outputs/apk/debug/app-debug.apk`.

Les tests unitaires couvrent le calcul du réveil, les cours annulés, le mode heure fixe
et le parsing des réponses EcoleDirecte.

## Structure

```
app/src/main/java/com/louskyfly/reveilecoledirecte/
  MainActivity.java       interface, réglages, connexion
  AlarmActivity.java      écran plein écran du réveil
  alarm/                  AlarmManager, récepteur, service, redémarrage
  data/                   cours, réglages, cache, calcul du réveil
  ed/                     client EcoleDirecte (GTK + 2FA + emploi du temps)
  sync/                   synchronisation et WorkManager
  util/                   formats de date
app/src/test/             tests JUnit
```

La version PC (Python) reste disponible :
<https://github.com/louskyfly/reveil-ecoledirecte>

## Licence

MIT — voir [LICENSE](LICENSE).
