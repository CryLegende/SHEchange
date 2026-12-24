<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHEchange

*Échanges entre deux joueurs : objets, SHCoins et EXP dans un menu commun, avec compte à rebours.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Un joueur envoie une demande avec `/echange <joueur>`, l'autre l'accepte d'un clic sur le message : le même menu s'ouvre
chez les deux. Chacun pose ses objets dans ses cases (à gauche) et voit l'offre de l'autre (à droite). Les SHCoins et
l'EXP se choisissent dans un dialogue du jeu, avec les écritures `50k` ou `1,5M`. Quand les deux sont prêts, un compte à
rebours se lance ; à sa fin, tout est revérifié puis tout part en même temps, ou rien.

Avec SHInventoryPages, un bouton du menu montre la page d'inventaire portée et leur nombre ; un clic droit passe à la page
suivante, un clic gauche à la précédente, comme sur l'objet des pages. L'inventaire affiché dessous change de page, l'offre
ne bouge pas, et les objets de chaque page se proposent comme les autres. Le bouton lance une commande au nom du joueur
(`menu.boutons.pages.commande`) ; il n'existe pas pour un joueur qui n'a qu'une page.

La demande arrive dans le chat, avec ses boutons. `demande-commandes` (`config.yml`) lance en plus des commandes de la
console, pour ouvrir une fenêtre par exemple : `{joueur}` celui qui reçoit, `{demandeur}` celui qui demande.

`/echange historique` montre au joueur ses derniers échanges faits, avec ce qu'il a donné et reçu ; un clic ouvre les deux
côtés de l'échange, en lecture seule, avec les vrais objets.

Utilisé sur : **Opale**.

## Sûreté

- Les vrais objets sont gardés par l'échange, le menu n'en montre que des copies. Le jeu ne touche jamais lui-même au
  haut du menu : chaque clic y est annulé puis refait par le plugin (prendre, poser, échanger avec le curseur, maj-clic),
  ou refusé (cases de l'autre, double clic, touches numériques, main secondaire, clic du milieu, glisser sur plusieurs
  cases, sacs, tout clic pendant le compte à rebours).
- Changer une offre retire l'état « prêt » des deux joueurs et arrête le compte à rebours.
- Un clic du joueur dans son inventaire qu'un autre plugin prend pour lui (l'objet des pages d'inventaire) ne ferme pas
  l'échange : le menu que cet autre plugin ouvrirait à la place est refusé, celui de l'échange reste.
- Juste avant la fin, l'argent et l'EXP de chacun sont revérifiés ; l'argent passe tout ou rien (un refus de l'économie
  remet chaque compte comme avant). Une vérification ratée ne fait rien bouger et les deux joueurs le savent.
- Menu fermé, déconnexion, mort, téléportation, changement de monde ou de mode de jeu, dégât subi, arrêt du serveur,
  rechargement du plugin : l'échange est annulé et chacun récupère son offre, dans son inventaire d'abord, le reste posé
  sur lui comme un `/give`. Un joueur mort la reçoit à sa réapparition.
- Pas d'échange avec soi-même, avec un joueur caché, hors de portée, dans un monde interdit ou dans un mode de jeu qui
  n'est pas permis ; une seule demande en attente entre deux joueurs, un seul échange à la fois par joueur.

Chaque échange, fait ou annulé, est noté dans une table MariaDB (objets complets, argent, EXP), lisible en jeu avec
`/shechange log` et `/shechange show`. Rien n'y est effacé ; `/echange historique` n'en montre que les échanges faits du
joueur, sur `historique.joueur.jours` jours et `historique.joueur.maximum` lignes au plus. Un échange fait lance aussi la commande `journal` de `config.yml` : par défaut une
ligne dans SHLogs (`plugins/SHLogs/SHEchange/<mois>/echanges`) avec les deux joueurs et ce que chacun a donné.

## Pour les autres plugins

Avant chaque demande, SHEchange lance `org.Cry_Legende.sHEchange.api.DemandeEchangeEvent` (annulable, sur le fil
principal) avec `getDemandeur()` et `getCible()`. Un plugin qui l'annule bloque la demande et prévient lui-même le joueur.

## Dépendances

- Optionnelles : `Vault` (SHCoins), `PlaceholderAPI` (`%shechange_demandes%`, `%shechange_demandes_par%`), `ViaVersion` (dialogue ou chat selon la
  version du client), `SHInventoryPages` (bouton des pages ; une offre rendue à l'arrêt du serveur est encore rangée dans
  les pages), `SHSkins` (têtes de l'historique)
- Chargées par Paper (`libraries:`) : HikariCP, pilote MariaDB

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/echange <joueur>` | `/trade` | Envoie une demande d'échange ; si ce joueur vous en a déjà fait une, elle est acceptée. | `shechange.use` |
| `/echange accepter [joueur]` | `/trade` | Accepte une demande (le bouton du message fait pareil). | `shechange.use` |
| `/echange refuser [joueur]` | `/trade` | Refuse une demande. | `shechange.use` |
| `/echange couper` | `/trade` | Coupe ou rétablit les demandes reçues (gardé sur le joueur). | `shechange.use` |
| `/echange historique` | `/trade` | Ses derniers échanges faits, avec ce qu'il a donné et reçu ; un clic montre les objets. | `shechange.use` |
| `/shechange log <joueur> [page]` | | Historique des échanges d'un joueur ; survol : ce que chacun a donné, clic : le détail. | `shechange.admin.log` |
| `/shechange show <numéro>` | | Détail d'un échange, objets avec leur infobulle complète. | `shechange.admin.show` |
| `/shechange cancel <joueur>` | | Annule l'échange en cours du joueur ; chacun récupère son offre. | `shechange.admin.cancel` |
| `/shechange reload` | | Relit `config.yml` et `messages.yml` ; un fichier illisible ne change rien et le message le nomme. La section `base-de-donnees` demande un redémarrage. | `shechange.admin.reload` |

`/shechange` marche aussi depuis la console. Sans argument, il rappelle les sous-commandes que l'on a le droit
d'utiliser.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shechange.use` | `/echange` (demander, accepter, refuser, couper, historique). | `op` |
| `shechange.admin` | Toutes les sous-commandes de `/shechange` (parent des quatre suivantes). | `op` |
| `shechange.admin.log` | `/shechange log`. | `op` |
| `shechange.admin.show` | `/shechange show`. | `op` |
| `shechange.admin.cancel` | `/shechange cancel`. | `op` |
| `shechange.admin.reload` | `/shechange reload`. | `op` |

## Placeholders

| Placeholder | Valeur |
|---|---|
| `%shechange_demandes%` | `on` si le joueur accepte les demandes d'échange, `off` s'il les a coupées. |
| `%shechange_demandes_par%` | Ceux dont il a une demande encore valable, `;Tom;tom;Lea;lea;` (vide sans demande) : un menu y cherche `;Tom;` avant de proposer d'accepter. |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHEchange/
├── <a href="src/main/resources/config.yml">config.yml</a>     règles, menu, saisie, sons, base de données
└── <a href="src/main/resources/messages.yml">messages.yml</a>   textes (MiniMessage)
</pre>

Les options nouvelles d'une version s'ajoutent seules aux fichiers du serveur, sans rien changer au reste.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`, après les tests (`src/test`). SHInventoryPages et SHSkins viennent de `mvn install` dans
leurs dossiers. `mvn install` met celui-ci dans le dépôt Maven local pour les plugins qui écoutent `DemandeEchangeEvent`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
