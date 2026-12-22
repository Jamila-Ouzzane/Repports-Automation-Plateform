# Forecasts

The second half of the "intelligence artificielle" part of the specification: anticipate
production problems before they happen. Anomalies say *what went wrong yesterday*; forecasts say
*which line is drifting and where it will be in a few days if nothing changes*, with a
preventive action.

It is a trend extension, not a trained model: the slope, the current level and the threshold are
all shown, so every forecast can be checked by hand. It is only valid if the line keeps behaving
as in the last three weeks.

## What is forecast

For each line, two daily indicators:

| Indicator | Threshold | Bad direction |
|---|---|---|
| Réalisation / objectif | achievement target (95 %) | down |
| Taux de défaut | 1 − quality target (1.5 %) | up |

Downtime is not forecast: breakdowns are sudden, which is what anomaly detection covers. A slow
rise of downtime shows up as falling achievement, and the explanation names it.

## Method

1. Take the line's **last 15 working days** (at least 8).
2. *Trend* = Theil–Sen slope: the median of the slopes between every pair of days. A single bad
   day (a breakdown, an incident) barely moves it, unlike a least-squares line.
3. *Current level* = the trend line's value on the last day (not the last day's raw value).
4. The trend is kept only if it is **in the bad direction** and the change over the 15 days is at
   least 3 × the line's day-to-day noise (median absolute deviation around the trend, × 1.4826),
   and at least 3 points of achievement or 0.3 point of defect rate.
5. *Forecast* = current level + slope × 5 working days (Sundays skipped).

Status:

- **Cible menacée**: the line is still within target today, and the trend crosses the threshold
  within the next 5 working days. The expected crossing day is shown.
- **En dégradation**: the line is degrading significantly but no crossing is expected in the
  5 days (or it is already past the threshold and getting worse).

## Cause and preventive action

| Indicator | What the data shows | Action |
|---|---|---|
| Réalisation | daily downtime rising (first vs last third of the window) | plan preventive maintenance |
| Réalisation | output falling without more downtime | check cadence: supply, staffing, settings |
| Taux de défaut | the defect type that increased most, and its station | check tool wear and settings of that station before the crossing day |

## Where forecasts appear

- **Accueil**: forecasts from the last day of data.
- **Tableau de bord**: when the period ends on the last day of data, with a small chart per line
  (history solid, forecast dashed, threshold grey dashed).
- **Rapports**: a *Prévisions* section when the report ends on the last day of data
  (a forecast of a past period would be meaningless).
- **E-mails**: one line per threatened target.

Users only see the forecasts of the report types they are allowed.

## Settings

```yaml
app:
  forecast:
    enabled: true
    window: 15             # last working days used to measure the trend
    min-history: 8
    horizon: 5             # working days forecast ahead
```

## Measured on the simulated data

The simulation has two slow drifts (see [data-schema.md](data-schema.md)): tooling wear on L07
that raises its defect rate over 35-day cycles, and wear on L01 that lowers its output over
28-day cycles. Running the forecast every day from September to November 2026:

- the L07 drift is reported every cycle, as *Cible menacée* several days before the crossing,
  then *En dégradation*;
- the L01 drift is reported on more than half of its degrading days;
- about **one false alert every 5 days** for the whole plant (a line that looks like it is
  drifting by chance, mostly the noisy L03). They are shown as *En dégradation* far more often
  than *Cible menacée*.

A forecast is a signal to look at the line, not a certainty.

## Possible next steps

- Feedback from the team (drift confirmed or not) to tune the significance level.
- Forecasts per shift or per station when the real data has enough volume.
- A seasonal model once a year of real history is available.
