# Anomaly detection

The "intelligence artificielle" part of the specification: the platform points out the days that
are unusual for a line, says what the data shows about the cause, and suggests where to look.
It is a statistical method, not a trained model: every alert can be explained with the figures
shown next to it, and it works from the first weeks of data.

## What is compared

Each day of each line is compared with **the same line's previous 20 working days** (its normal):

| Indicator | Flagged when | Smallest difference reported |
|---|---|---|
| Temps d'arrêt (min / day) | higher than usual | +45 min |
| Réalisation / objectif | lower than usual | −3 points |
| Taux de défaut | higher than usual | +0.4 point |

Only the "bad" direction counts: a day much better than usual is not an anomaly.

Comparing a line with itself, not with the targets, means a line that is always a bit weaker
(L03 in the simulation) is not flagged every day: the targets and **Lignes à surveiller** already
show that. Anomalies show **what changed**.

## How a day is flagged

1. *Usual value* = median of the line's previous 20 working days (needs at least 7).
2. *Typical spread* = median absolute deviation of those days × 1.4826, with a minimum
   (1.5 points, 15 min, 0.2 point) so that a very stable line is not flagged for tiny changes.
3. *Score* = (day − usual) / typical spread, in the bad direction.
4. Score ≥ 3.5 and difference ≥ the smallest difference above → **À surveiller**;
   score ≥ 6 → **Critique**.

Median and median deviation are used instead of mean and standard deviation so that one bad day
in the history does not hide the next one.

A breakdown also lowers the output: when downtime and achievement are both flagged on the same
day, it is reported once, as downtime, with the output loss in the explanation.

## Cause and suggested action

| Indicator | What the data shows | Suggested action |
|---|---|---|
| Temps d'arrêt | the shift with the most downtime, the output loss | find the cause of the stop with maintenance |
| Réalisation | the slowest shift, no abnormal stop | check supply, staffing and settings |
| Taux de défaut | the shift with the most defects, the main defect type and its station (defect file) | check that station: tooling, settings, training |

These are starting points for the team, written from the data; they do not replace the
analysis on the line.

## Where anomalies appear

- **Accueil**: anomalies of the last 7 days of data.
- **Tableau de bord**: anomalies of the chosen period and line.
- **Rapports**: an *Anomalies détectées* section (production anomalies in the production report,
  defect anomalies in the quality report), with the suggested actions for the 5 most recent.
- **E-mails**: the number of anomalies and the 3 most recent.

Users only see the anomalies of the report types they are allowed.

## Settings

In `application.yml`:

```yaml
app:
  anomaly:
    enabled: true
    window: 20             # previous working days used as the normal
    min-history: 7
    attention-score: 3.5
    critical-score: 6
```

Raise `attention-score` if there are too many alerts, lower it to see more. The smallest
differences are in `Metric.java`. On the simulated data, about one line-day in eight is flagged:
the simulation has a breakdown on ~3 % of shifts and a quality incident on ~2 %; ordinary days
are not flagged.

## Possible next steps

- **Prediction**: forecast the next days' output and defect rate per line from the trend.
- **Recurring anomalies**: the same station or shift flagged several times in a month.
- Feedback from the team (cause confirmed or not) to tune the thresholds.
