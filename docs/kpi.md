# Indicators (KPI)

All indicators are computed in one place, `KpiCalculator`, from the production rows
(and the defect rows for the Pareto). The home page, the dashboard and the reports all use
the same results, so a figure never differs between two screens.

> The formulas below are common in wiring harness plants but are **assumptions**: confirm them,
> and the targets, with the company. Each one is a single method in `Figures`, so changing a
> formula is a one-line change plus its test.

## Formulas

For a set of rows (a period, a line, a shift, a project…):

| Indicator | Formula | Example |
|---|---|---|
| Production | Σ `Qty_Produced` | 59 379 |
| Objectif | Σ `Qty_Target` | 61 200 |
| Écart | Production − Objectif | −1 821 |
| Taux de réalisation | Production / Objectif | 97,0 % |
| Défauts | Σ `Qty_Defects` | 815 |
| Taux de défaut | Défauts / Production | 1,37 % |
| Taux de qualité | (Production − Défauts) / Production | 98,63 % |
| PPM | Défauts / Production × 1 000 000 | 13 725 |
| Disponibilité | 1 − Σ `Downtime_Min` / (nombre de lignes du fichier × 480 min) | 96,6 % |

A rate that cannot be computed (e.g. quality rate when nothing was produced) is shown as
"—", never as 0 %.

## Breakdowns

- **By line**, **by project**: sorted by name.
- **By shift**: Matin, Après-midi, Nuit.
- **By period** (évolution): by day for up to 31 days, by ISO week (Monday to Sunday,
  label `S45 2026`) up to 120 days, by month beyond. Only periods with data are listed.
- **Defect Pareto**: defect types from the defect file, from most to least frequent,
  with their share and cumulative share.

## Targets and alerts

Set in `application.yml`:

```yaml
app:
  kpi:
    achievement-target: 0.95   # produced / target
    quality-target: 0.985      # (produced - defects) / produced
```

A line is listed in **Lignes à surveiller** when its achievement or quality rate is
below target.

## Consistency check between the two files

The defect file details the defects counted in the production file. For a period,
Σ `Defect_Count` should equal Σ `Qty_Defects`. When the defect file was imported and the two
totals differ, a warning is shown. If no defect file was imported, nothing is compared.
