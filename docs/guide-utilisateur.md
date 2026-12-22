# Guide utilisateur

Plateforme de reporting de production : indicateurs, tableau de bord, rapports PDF et Excel,
historique et envois automatiques par e-mail.

## Rôles

| | Employé | Responsable | Administrateur |
|---|:-:|:-:|:-:|
| Accueil et tableau de bord | ✓ | ✓ | ✓ |
| Consulter et télécharger les rapports de l’historique | ✓ | ✓ | ✓ |
| Générer un rapport | | ✓ | ✓ |
| Importer des fichiers Excel | | ✓ | ✓ |
| Gérer les utilisateurs, les envois planifiés, la connexion ERP | | | ✓ |

En plus du rôle, chaque compte a des **rapports autorisés** (production, qualité). Un utilisateur
ne voit que la partie correspondante du tableau de bord et de l’historique. Les administrateurs
voient tout.

## Se connecter

Ouvrir l’adresse de la plateforme, saisir l’identifiant et le mot de passe donnés par
l’administrateur. Pour changer son mot de passe : cliquer sur son nom en haut à droite
(8 caractères minimum).

## Accueil

Résumé des **7 derniers jours de données** : production, réalisation par rapport à l’objectif,
disponibilité, taux de qualité, défauts, les **prévisions**, les **anomalies** de ces jours et la liste des **lignes à surveiller**
(sous l’objectif).

## Tableau de bord

Menu **Tableau de bord**.

- **Période** : boutons 7 jours, 30 jours, mois en cours, mois précédent, 12 mois, ou dates libres
  (366 jours au maximum).
- **Ligne** : toutes les lignes ou une seule. Dans le tableau en bas, cliquer sur une ligne affiche
  son détail.
- Les courbes sont par jour jusqu’à 31 jours, par semaine jusqu’à 120 jours, par mois au-delà.
- Les valeurs **en rouge** sont sous l’objectif : réalisation < 95 %, qualité < 98,5 %
  (objectifs réglables par le service informatique).
- Passer la souris sur un graphique affiche les valeurs exactes.

| Indicateur | Calcul |
|---|---|
| Réalisation | production ÷ objectif |
| Écart | production − objectif |
| Disponibilité | 1 − minutes d’arrêt ÷ temps d’ouverture (480 min par équipe) |
| Taux de qualité | (production − défauts) ÷ production |
| PPM | défauts ÷ production × 1 000 000 |
| Pareto | types de défauts du plus fréquent au moins fréquent, avec le cumul en % |

## Anomalies

La plateforme signale les **jours inhabituels** de chaque ligne, en les comparant aux 20 jours de
travail précédents **de la même ligne** :

- **Temps d’arrêt** nettement plus long que d’habitude (panne) ;
- **Réalisation** nettement plus basse sans arrêt anormal (cadence) ;
- **Taux de défaut** nettement plus haut (incident qualité).

Pour chaque anomalie : la valeur du jour, la valeur habituelle, l’équipe concernée, le constat
(par exemple le type de défaut principal et son poste) et une **piste d’action**. Le niveau
**Critique** indique un écart très fort, **À surveiller** un écart net.

Les anomalies sont sur l’accueil (7 derniers jours), sur le tableau de bord (période choisie),
dans les rapports (section *Anomalies détectées*) et dans les e-mails. Chacun ne voit que les
anomalies des rapports auxquels il a accès. Les pistes d’action sont des points de départ :
elles ne remplacent pas l’analyse sur la ligne.

## Prévisions

La plateforme prolonge la **tendance des 15 derniers jours de travail** de chaque ligne sur les
**5 prochains** jours, pour agir avant le problème :

- **Réalisation** en baisse régulière ;
- **Taux de défaut** en hausse régulière.

Pour chaque ligne concernée : la pente (par exemple « +0,20 pt / jour »), le niveau actuel, le
niveau prévu dans 5 jours, le seuil, le constat (arrêts en hausse, type de défaut et poste qui
augmentent) et une **action préventive**. Le statut **Cible menacée** indique que l’objectif
sera franchi dans les 5 jours (avec la date prévue), **En dégradation** une baisse nette sans
franchissement prévu, ou une ligne déjà hors objectif qui continue de se dégrader.

Les prévisions partent du dernier jour de données : elles sont sur l’accueil, sur le tableau de
bord quand la période se termine ce jour-là (avec un petit graphique : historique en trait plein,
prévision en pointillés, seuil en gris), dans les rapports qui se terminent ce jour-là (section
*Prévisions*) et dans les e-mails. Une prévision suppose que rien ne change : c’est un signal pour
regarder la ligne, pas une certitude.

## Rapports

### Générer un rapport (responsables, administrateurs)

Menu **Rapports › Générer un rapport** : choisir le type (production ou qualité), la période et le
format, puis **Générer et télécharger**.

- **PDF** : mise en page avec indicateurs, graphiques et tableaux, à imprimer ou à envoyer.
- **Excel** : les mêmes tableaux avec de vraies valeurs numériques, pour faire ses propres calculs.

Le rapport est aussi ajouté à l’historique.

### Historique

Menu **Rapports** : tous les rapports générés, à la main ou automatiquement (mention
*Planifié*). Rechercher par type, format ou période, puis **Télécharger**. La recherche par période
garde les rapports qui couvrent au moins un jour de l’intervalle.

## Importer les données (responsables, administrateurs)

Menu **Imports**. Deux fichiers Excel (`.xlsx`, 10 Mo maximum), avec les titres de colonnes en
première ligne :

| Fichier | Feuille | Colonnes |
|---|---|---|
| Production | `Production` | Production_Date, Shift, Line, Project, Reference, Qty_Target, Qty_Produced, Qty_Defects, Downtime_Min |
| Défauts | `Defauts` | Inspection_Date, Shift, Line, Reference, Defect_Type, Station, Defect_Count |

Règles :

- dates au format date Excel, `JJ/MM/AAAA` ou `AAAA-MM-JJ` ; équipe : Matin, Après-midi ou Nuit ;
- quantités : nombres entiers positifs ; défauts ≤ production ;
- une seule ligne par jour, équipe et ligne de production (fichier de production).

Le fichier est **entièrement vérifié avant l’enregistrement**. S’il contient une erreur, rien
n’est enregistré et la page liste chaque erreur avec sa ligne et sa colonne Excel : corriger le
fichier puis l’importer de nouveau. Un nouvel import **remplace** les données déjà importées pour
les mêmes jours, il ne les additionne pas.

Si la plateforme est reliée à l’ERP, la production est lue directement dans l’ERP et la page
d’import l’indique.

## Administration

Menu **Administration** (administrateurs).

### Utilisateurs

Créer un compte : identifiant, nom, e-mail, rôle, rapports autorisés, mot de passe initial.
Un compte qui ne doit plus servir est **désactivé**, pas supprimé, pour garder la trace de ce
qu’il a fait. Un administrateur ne peut pas désactiver son propre compte ni retirer son propre rôle.

### Envois planifiés

Un envoi génère un rapport, l’ajoute à l’historique et l’envoie par e-mail en pièce jointe, avec
les principaux indicateurs dans le message.

| Fréquence | Envoyé | Le rapport couvre |
|---|---|---|
| Quotidien | tous les jours à l’heure choisie (8 h par défaut) | la veille |
| Hebdomadaire | le jour de la semaine choisi | la semaine précédente, du lundi au dimanche |
| Mensuel | le jour du mois choisi (1 à 28) | le mois précédent |

- **Destinataires** : une adresse par ligne, ou cliquer sur le nom d’un utilisateur pour l’ajouter.
- **Envoyer maintenant** : envoie tout de suite, pour vérifier les destinataires et le contenu.
- **Suspendre / Activer** : arrête les envois sans perdre le réglage.
- La colonne *Dernier envoi* indique le résultat : **Envoyé**, **Aucune donnée** (par exemple un
  dimanche, ou les fichiers pas encore importés : rien n’est envoyé) ou **Échec** (le message
  donne la cause ; le rapport reste dans l’historique).
- Les heures sont celles du serveur, rappelées en bas de la page.

### Connexion ERP

Affiche la source des données utilisée et, si le service informatique a configuré l’ERP, permet de
**tester la connexion** : le test lit les 7 derniers jours et affiche des exemples de lignes, sans
rien modifier. Les paramètres eux-mêmes sont réglés par le service informatique.

## Questions fréquentes

**Le tableau de bord est vide.** Aucune donnée n’a été importée, ou la période choisie n’en contient
pas : vérifier la date « Données disponibles jusqu’au » sous les filtres.

**Je ne vois pas les rapports qualité.** Le compte n’a que les rapports de production autorisés :
demander l’accès à un administrateur.

**Les chiffres des deux fichiers ne concordent pas.** Un avertissement s’affiche quand le total des
défauts du fichier de production diffère du fichier des défauts sur la période : vérifier les deux
fichiers importés pour ces jours.

**Un rapport de l’historique ne se télécharge plus.** Son fichier a été supprimé du serveur : le
générer de nouveau.
