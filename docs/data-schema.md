# Data schema (simulated)

The company's real data is confidential, so this project uses an **invented format** that is close
to what a wiring harness plant typically tracks. Everything in the generated files is fake.

When the real export format is known:

| What changed | Where to change it |
|---|---|
| Column names | `app.import` in `src/main/resources/application.yml` (no code change) |
| Columns added or removed | `ProductionRecord` / `DefectRecord`, `SampleExcelWriter`, `ImportMappingProperties` |
| KPI formulas | `KpiService` (phase 3) and its tests |
| ERP connection | Views and read-only account created by the company's IT team, see [erp-integration.md](erp-integration.md) |

## File 1: Production (sheet `Production`)

One row = what one line produced during one shift.

| Column | Field key | Type | Example | Rules |
|---|---|---|---|---|
| Production_Date | `date` | date | 15/12/2026 | required |
| Shift | `shift` | text | Matin / Après-midi / Nuit | required, one of the three values |
| Line | `line` | text | L01 … L08 | required |
| Project | `project` | text | PRJ-ALPHA | required |
| Reference | `reference` | text | HRN-10234 | required |
| Qty_Target | `qty-target` | integer | 450 | ≥ 0 |
| Qty_Produced | `qty-produced` | integer | 432 | ≥ 0 |
| Qty_Defects | `qty-defects` | integer | 6 | 0 ≤ value ≤ Qty_Produced |
| Downtime_Min | `downtime-min` | integer | 25 | 0 ≤ value ≤ 480 |

Uniqueness: one row per (Production_Date, Shift, Line).

## File 2: Defects (sheet `Defauts`)

One row = defects of one type found on one line during one shift.
For a given date/shift/line, `Defect_Count` adds up to `Qty_Defects` of the production file.

| Column | Field key | Type | Example |
|---|---|---|---|
| Inspection_Date | `date` | date | 15/12/2026 |
| Shift | `shift` | text | Nuit |
| Line | `line` | text | L03 |
| Reference | `reference` | text | HRN-20410 |
| Defect_Type | `defect-type` | text | Mauvais sertissage |
| Station | `station` | text | Test électrique |
| Defect_Count | `count` | integer | 3 |

Defect types: Mauvais sertissage, Fil inversé, Circuit ouvert (Test électrique);
Connecteur endommagé, Clip manquant, Ruban mal posé (Contrôle visuel);
Longueur hors tolérance (Contrôle dimensionnel).

## Import validation

Checked in this order; a file is saved only if no error is found (all or nothing).

1. **Format**: `.xlsx` extension, readable Excel workbook, 10 MB maximum.
2. **Sheet**: the configured sheet (`Production` / `Defauts`); if the workbook has only one sheet, that one is used.
3. **Columns**: header row = first row; names compared without case; extra columns are ignored;
   every missing column is reported (`Le fichier est invalide : colonne X manquante.`).
4. **Rows**: completely empty rows are skipped (and counted). Every other row is checked:
   - required cells not empty;
   - dates as Excel dates, or text `JJ/MM/AAAA`, `J/M/AAAA` or `AAAA-MM-JJ`;
   - whole numbers within limits (see the Rules column above; defect count ≥ 1);
   - shift is Matin, Après-midi or Nuit (case ignored);
   - production: `Qty_Defects` ≤ `Qty_Produced`;
   - no duplicate key: (date, shift, line) for production,
     (date, shift, line, reference, defect type) for defects.

Every error is listed with its Excel row number and column. A valid import **replaces** the rows
already stored for the same days.

Not checked yet: consistency between the two files (defect details adding up to `Qty_Defects`),
because they are imported separately.

## Simulation rules

Defined in `SyntheticDataFactory`:

- 8 lines on 4 projects, 3 shifts of 480 min, no production on Sunday.
- Most lines run close to target (±3%); night shift about 3 points lower.
- Two weaker lines so reports have something to show: **L03** on output (about 91% of target),
  **L05** on quality (about 1.9% defects).
- Downtime reduces output: 0–30 min per shift, and about 3% of shifts have a breakdown of 60–180 min.
- Defect rate about 1.0–1.3% on the other lines; about 2% of shifts have a quality incident at 4–6%.
- Two slow drifts for the forecasts: **L07** tooling wear (defect rate from 0.5 % rising by up to
  1.6 points over 35-day cycles, mostly *Mauvais sertissage*), **L01** wear (output down by up to
  9 points over 28-day cycles).
- The same seed always gives the same values for a given day.

## Invalid sample files (`sample-data/invalid/`)

Used to show the import validation (phase 2):

| File | Expected error |
|---|---|
| `01_colonne_manquante.xlsx` | Colonne Production_Date manquante |
| `02_valeurs_incorrectes.xlsx` | "N/A" in Qty_Produced, negative Qty_Target, unknown shift "Soir", invalid date |
| `03_lignes_vides.xlsx` | Empty rows, empty Line cell |
| `04_incoherences.xlsx` | Qty_Defects > Qty_Produced, duplicated row |
| `05_pas_un_excel.xlsx` | Not a valid Excel file |
