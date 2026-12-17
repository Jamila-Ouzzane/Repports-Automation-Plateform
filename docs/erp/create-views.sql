-- Modèle des vues à créer sur l'ERP (DB2 for IBM i), à adapter par le service informatique.
-- Les noms entre <...> sont à remplacer par les tables et colonnes réelles de l'ERP.
-- La plateforme ne lit QUE ces vues, avec un compte qui n'a que le droit SELECT dessus.

-- 1. Bibliothèque dédiée (une fois)
CREATE SCHEMA REPORTING;

-- 2. Production : une ligne par jour x équipe x ligne de production x référence (obligatoire)
CREATE OR REPLACE VIEW REPORTING.V_PRODUCTION AS
SELECT
    -- Date de production, type DATE. Si l'ERP stocke la date en nombre :
    --   AAAAMMJJ : DATE(TIMESTAMP_FORMAT(CHAR(<COL_DATE>), 'YYYYMMDD'))
    --   CAAMMJJ  : DATE(TIMESTAMP_FORMAT(CHAR(<COL_DATE> + 19000000), 'YYYYMMDD'))
    <COL_DATE>                       AS PRODUCTION_DATE,
    <COL_EQUIPE>                     AS SHIFT,          -- code équipe (1/2/3, M/A/N...) : voir app.erp.shift-codes
    TRIM(<COL_LIGNE>)                AS LINE,           -- ex. L01
    TRIM(<COL_PROJET>)               AS PROJECT,        -- projet / client
    TRIM(<COL_ARTICLE>)              AS REFERENCE,      -- référence du faisceau
    <COL_QTE_PREVUE>                 AS QTY_TARGET,     -- quantité objectif de l'équipe
    <COL_QTE_PRODUITE>               AS QTY_PRODUCED,   -- quantité produite (bonnes + mauvaises)
    <COL_QTE_DEFAUTS>                AS QTY_DEFECTS,    -- pièces défectueuses
    COALESCE(<COL_ARRET_MIN>, 0)     AS DOWNTIME_MIN    -- minutes d'arrêt
FROM <BIBLIOTHEQUE_ERP>.<TABLE_PRODUCTION>
-- Si la production est déclarée par OF ou par heure, regrouper :
-- GROUP BY <COL_DATE>, <COL_EQUIPE>, <COL_LIGNE>, <COL_PROJET>, <COL_ARTICLE>
;

-- 3. Détail des défauts (facultatif : sans cette vue, il vient des fichiers Excel importés)
CREATE OR REPLACE VIEW REPORTING.V_DEFECTS AS
SELECT
    <COL_DATE_CONTROLE>              AS INSPECTION_DATE,
    <COL_EQUIPE>                     AS SHIFT,
    TRIM(<COL_LIGNE>)                AS LINE,
    TRIM(<COL_ARTICLE>)              AS REFERENCE,
    TRIM(<COL_TYPE_DEFAUT>)          AS DEFECT_TYPE,    -- libellé du défaut, ex. Mauvais sertissage
    TRIM(<COL_POSTE>)                AS STATION,        -- poste de contrôle
    <COL_NOMBRE>                     AS DEFECT_COUNT
FROM <BIBLIOTHEQUE_ERP>.<TABLE_DEFAUTS>;

-- 4. Compte de lecture : droit SELECT sur les vues uniquement
--    (le profil est créé côté IBM i, par exemple CRTUSRPRF USRPRF(RPTREAD) ... )
GRANT SELECT ON REPORTING.V_PRODUCTION TO RPTREAD;
GRANT SELECT ON REPORTING.V_DEFECTS    TO RPTREAD;

-- 5. Vérification
SELECT * FROM REPORTING.V_PRODUCTION
WHERE PRODUCTION_DATE >= CURRENT DATE - 7 DAYS
FETCH FIRST 20 ROWS ONLY;
