# Guide d'intégration ERP

Ce guide s'adresse au **service informatique** qui relie la plateforme de reporting à l'ERP de
l'entreprise (DB2 for IBM i). La plateforme a été développée sans accès aux données de l'ERP :
c'est le service informatique qui fait le lien, sans que les développeurs voient les données.

En résumé :

1. créer deux vues SQL qui présentent les données sous la forme attendue ;
2. créer un compte qui n'a que le droit de lecture sur ces vues ;
3. renseigner trois variables d'environnement ;
4. tester depuis la plateforme (**Administration › Connexion ERP › Tester la connexion**) ;
5. basculer la plateforme sur l'ERP.

## 1. Ce que la plateforme lit

La plateforme lit **uniquement en lecture** des données de production agrégées. Elle n'écrit
jamais dans l'ERP.

### Vue `REPORTING.V_PRODUCTION` (obligatoire)

Une ligne par **jour × équipe × ligne de production × référence**.

| Colonne | Type | Contenu | Exemple |
|---|---|---|---|
| `PRODUCTION_DATE` | DATE | Jour de production | 2026-12-01 |
| `SHIFT` | CHAR / nombre | Code de l'équipe (voir § 4) | 1 |
| `LINE` | CHAR | Ligne de production | L01 |
| `PROJECT` | CHAR | Projet ou client | PRJ-A |
| `REFERENCE` | CHAR | Référence du produit | REF-1 |
| `QTY_TARGET` | entier | Quantité objectif de l'équipe | 460 |
| `QTY_PRODUCED` | entier | Quantité produite (bonnes + défectueuses) | 452 |
| `QTY_DEFECTS` | entier | Pièces défectueuses | 6 |
| `DOWNTIME_MIN` | entier | Minutes d'arrêt de la ligne | 15 |

### Vue `REPORTING.V_DEFECTS` (facultative)

Détail des défauts, utilisé pour le Pareto. Sans cette vue, le détail des défauts continue de
venir des fichiers Excel importés dans la plateforme.

| Colonne | Type | Contenu | Exemple |
|---|---|---|---|
| `INSPECTION_DATE` | DATE | Jour du contrôle | 2026-12-01 |
| `SHIFT` | CHAR / nombre | Code de l'équipe | 1 |
| `LINE` | CHAR | Ligne de production | L01 |
| `REFERENCE` | CHAR | Référence du produit | REF-1 |
| `DEFECT_TYPE` | CHAR | Type de défaut | Mauvais sertissage |
| `STATION` | CHAR | Poste de contrôle | Test électrique |
| `DEFECT_COUNT` | entier | Nombre de défauts | 3 |

Le modèle [`docs/erp/create-views.sql`](erp/create-views.sql) contient ces deux vues avec des
emplacements `<...>` à remplacer par les tables et colonnes réelles.

**Pourquoi des vues ?** Le schéma de l'ERP reste confidentiel et peut évoluer : seules les vues
sont à adapter, la plateforme ne change pas. Il est aussi possible de remplacer les requêtes par
défaut (voir § 4), mais les vues sont plus simples à maintenir et à contrôler.

### Formats acceptés

- **Dates** : type DATE ou TIMESTAMP de préférence. Les dates numériques `AAAAMMJJ` (20261201) et
  `CAAMMJJ` (1261201) sont aussi lues, mais la vue doit alors filtrer correctement sur la période
  (voir le modèle SQL).
- **Textes** : les espaces de fin des colonnes CHAR sont supprimés automatiquement.
- **Quantités** : nombres positifs ; les décimales sont arrondies.
- Une valeur vide ou illisible arrête la lecture avec un message qui indique la **ligne** et la
  **colonne** en cause : aucune donnée n'est ignorée sans le dire.

## 2. Compte de lecture

Créer un profil dédié (par exemple `RPTREAD`) qui n'a **que** le droit `SELECT` sur les deux vues.
La plateforme se protège aussi elle-même :

- la connexion est ouverte en mode lecture seule ;
- seules des requêtes `SELECT` (ou `WITH ... SELECT`) sont acceptées au démarrage ;
- chaque requête est limitée en durée (60 s) et en nombre de lignes (500 000) ;
- le mot de passe n'est jamais affiché ni écrit dans les journaux.

## 3. Variables d'environnement

| Variable | Exemple | Rôle |
|---|---|---|
| `ERP_URL` | `jdbc:as400://serveur-ibmi;naming=sql;libraries=REPORTING;date format=iso` | Adresse JDBC (pilote jt400, inclus dans la plateforme) |
| `ERP_USER` | `RPTREAD` | Compte de lecture |
| `ERP_PASSWORD` | | Mot de passe du compte |
| `APP_DATASOURCE_MODE` | `erp` | Source des données : `excel` (défaut), `erp` |

Ces variables sont lues avec le profil de production (`SPRING_PROFILES_ACTIVE=prod`, voir le README).

Avec une connexion chiffrée (TLS), ajouter `;secure=true` à l'adresse.

Ports à ouvrir entre le serveur de la plateforme et l'IBM i (valeurs habituelles) : 449
(as-svrmap), 8471 (as-database), 8476 (as-signon) ; en TLS 9471 et 9476.

## 4. Réglages facultatifs

Ces réglages se mettent dans un fichier `application.yml` placé à côté de l'application (ou passé
avec `--spring.config.additional-location=...`) :

```yaml
app:
  erp:
    # Codes équipe de l'ERP -> MATIN, APRES_MIDI ou NUIT
    # (les libellés "Matin", "Après-midi", "Nuit" sont reconnus sans réglage)
    shift-codes:
      "1": MATIN
      "2": APRES_MIDI
      "3": NUIT
    query-timeout-seconds: 60
    max-rows: 500000
    queries:
      # Paramètres :from et :to = première et dernière date de la période demandée
      production: >
        SELECT PRODUCTION_DATE, SHIFT, LINE, PROJECT, REFERENCE,
               QTY_TARGET, QTY_PRODUCED, QTY_DEFECTS, DOWNTIME_MIN
        FROM REPORTING.V_PRODUCTION
        WHERE PRODUCTION_DATE BETWEEN :from AND :to
      # Vide = détail des défauts depuis les fichiers Excel importés
      defects: >
        SELECT INSPECTION_DATE, SHIFT, LINE, REFERENCE, DEFECT_TYPE, STATION, DEFECT_COUNT
        FROM REPORTING.V_DEFECTS
        WHERE INSPECTION_DATE BETWEEN :from AND :to
      latest-date: SELECT MAX(PRODUCTION_DATE) FROM REPORTING.V_PRODUCTION
```

Les requêtes peuvent être écrites directement sur les tables de l'ERP, à condition de renvoyer les
colonnes ci-dessus (avec `AS` si les noms diffèrent).

## 5. Tester puis basculer

1. Renseigner `ERP_URL`, `ERP_USER` et `ERP_PASSWORD` **sans changer** `APP_DATASOURCE_MODE` :
   la plateforme continue d'utiliser les fichiers Excel.
2. Se connecter en administrateur, ouvrir **Administration › Connexion ERP** et cliquer sur
   **Tester la connexion**. Le test se connecte, lit la dernière date disponible puis les 7 derniers
   jours, et affiche des exemples de lignes lues, ou l'erreur précise.
3. Quand le test est réussi, définir `APP_DATASOURCE_MODE=erp` et redémarrer. Le tableau de bord,
   les rapports et les envois planifiés utilisent alors l'ERP.

Pour revenir aux fichiers Excel : `APP_DATASOURCE_MODE=excel` et redémarrer.

## 6. Performances

Chaque affichage du tableau de bord ou génération de rapport lit la période demandée (30 jours par
défaut). Pour des temps de réponse courts :

- les vues doivent pouvoir filtrer sur la date : un index sur la colonne date des tables sources
  est recommandé ;
- si la production est déclarée très finement (par OF ou par heure), regrouper dans la vue par
  jour, équipe, ligne et référence.

## 7. Messages d'erreur fréquents

| Message | Cause probable |
|---|---|
| `Connexion à l'ERP impossible : ... connect` | Serveur ou ports inaccessibles, adresse incorrecte |
| `... password is incorrect` / `... not authorized` | Compte, mot de passe ou droits sur les vues |
| `Lecture de l'ERP impossible (production) : ... not found` | Vue absente ou bibliothèque non accessible (`libraries=`) |
| `Colonne X absente du résultat` | La vue ou la requête ne renvoie pas la colonne X (ajouter `AS X`) |
| `Ligne n du résultat ERP, colonne SHIFT : équipe inconnue « 4 »` | Code équipe à déclarer dans `app.erp.shift-codes` |
| `Ligne n ..., colonne PRODUCTION_DATE : date illisible` | Format de date non reconnu : convertir en DATE dans la vue |
| `... doit être une seule requête SELECT` (au démarrage) | Une requête configurée n'est pas une simple lecture |

## 8. Autre base de données

La connexion passe par JDBC : une autre base (SQL Server, Oracle, PostgreSQL...) fonctionne de la
même façon, avec son adresse JDBC et son pilote ajouté à l'application (`app.erp.driver-class-name`
si le pilote ne se déclare pas tout seul).
