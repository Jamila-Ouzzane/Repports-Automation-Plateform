// Dashboard charts (Chart.js). The data comes from DashboardCharts.java; rates are in percent.
(function () {
    const BLUE = '#1F4E8C';
    const GREY = '#A9B4C2';
    const RED = '#B42318';
    const LIGHT_RED = '#E8A39C';

    const num = v => v == null ? '—' : Math.round(v).toLocaleString('fr-FR');
    const pct = v => v == null ? '—' : v.toLocaleString('fr-FR', {minimumFractionDigits: 1, maximumFractionDigits: 2}) + ' %';

    Chart.defaults.font.family = 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif';
    Chart.defaults.font.size = 12;
    Chart.defaults.maintainAspectRatio = false;
    Chart.defaults.plugins.legend.labels.boxWidth = 12;

    function draw(id, config) {
        const canvas = document.getElementById(id);
        if (canvas) {
            new Chart(canvas, config);
        }
    }

    /** Dashed horizontal line showing a target. */
    function targetLine(label, value, count) {
        return {
            type: 'line', label: label, data: Array(count).fill(value),
            borderColor: RED, borderDash: [6, 4], borderWidth: 1.5, pointRadius: 0, fill: false, order: 0
        };
    }

    /** Axis range that shows the differences between rates close to 100 %. */
    function rateAxis(values, target) {
        const known = values.filter(v => v != null).concat([target]);
        const min = Math.min(...known);
        const max = Math.max(...known);
        const margin = Math.max((max - min) * 0.3, 0.5);
        return {min: Math.max(0, Math.floor((min - margin) * 2) / 2), max: Math.min(100, Math.ceil((max + margin) * 2) / 2),
            ticks: {callback: v => pct(v)}};
    }

    function rateTooltip() {
        return {callbacks: {label: c => c.dataset.label + ' : ' + pct(c.parsed.y)}};
    }

    /** Bars in red when below target (rate) and in blue otherwise. */
    function colorsBelow(values, target) {
        return values.map(v => v != null && v < target ? LIGHT_RED : BLUE);
    }

    window.drawDashboard = function (data) {
        const periods = data.periods;
        draw('productionChart', {
            type: 'bar',
            data: {
                labels: periods.labels,
                datasets: [
                    {label: 'Production', data: periods.produced, backgroundColor: BLUE, order: 2},
                    {type: 'line', label: 'Objectif', data: periods.target, borderColor: GREY, backgroundColor: GREY,
                        borderWidth: 2, pointRadius: 2, order: 1}
                ]
            },
            options: {
                scales: {y: {beginAtZero: true, ticks: {callback: v => num(v)}}},
                plugins: {tooltip: {callbacks: {label: c => c.dataset.label + ' : ' + num(c.parsed.y)}}}
            }
        });

        const shifts = data.shifts;
        draw('shiftChart', {
            type: 'bar',
            data: {
                labels: shifts.labels,
                datasets: [
                    {label: 'Réalisation', data: shifts.achievement,
                        backgroundColor: colorsBelow(shifts.achievement, data.achievementTarget), order: 1},
                    targetLine('Cible', data.achievementTarget, shifts.labels.length)
                ]
            },
            options: {scales: {y: rateAxis(shifts.achievement, data.achievementTarget)}, plugins: {tooltip: rateTooltip()}}
        });

        const lines = data.lines;
        draw('lineAchievementChart', {
            type: 'bar',
            data: {
                labels: lines.labels,
                datasets: [
                    {label: 'Réalisation', data: lines.achievement,
                        backgroundColor: colorsBelow(lines.achievement, data.achievementTarget), order: 1},
                    targetLine('Cible', data.achievementTarget, lines.labels.length)
                ]
            },
            options: {scales: {y: rateAxis(lines.achievement, data.achievementTarget)}, plugins: {tooltip: rateTooltip()}}
        });
        draw('lineQualityChart', {
            type: 'bar',
            data: {
                labels: lines.labels,
                datasets: [
                    {label: 'Taux de qualité', data: lines.quality,
                        backgroundColor: colorsBelow(lines.quality, data.qualityTarget), order: 1},
                    targetLine('Cible', data.qualityTarget, lines.labels.length)
                ]
            },
            options: {scales: {y: rateAxis(lines.quality, data.qualityTarget)}, plugins: {tooltip: rateTooltip()}}
        });

        // Maximum defect rate allowed by the quality target, e.g. 100 − 98.5 = 1.5 %
        const maxDefectRate = Math.round((100 - data.qualityTarget) * 100) / 100;
        draw('defectRateChart', {
            type: 'line',
            data: {
                labels: periods.labels,
                datasets: [
                    {label: 'Taux de défaut', data: periods.defectRate, borderColor: BLUE, backgroundColor: BLUE,
                        borderWidth: 2, pointRadius: 2, spanGaps: true},
                    targetLine('Maximum', maxDefectRate, periods.labels.length)
                ]
            },
            options: {
                scales: {y: {beginAtZero: true, ticks: {callback: v => pct(v)}}},
                plugins: {tooltip: rateTooltip()}
            }
        });

        const pareto = data.pareto;
        draw('paretoChart', {
            type: 'bar',
            data: {
                labels: pareto.labels,
                datasets: [
                    {label: 'Défauts', data: pareto.counts, backgroundColor: BLUE, yAxisID: 'y', order: 2},
                    {type: 'line', label: 'Cumul', data: pareto.cumulative, borderColor: RED, backgroundColor: RED,
                        borderWidth: 2, pointRadius: 2, yAxisID: 'y1', order: 1}
                ]
            },
            options: {
                scales: {
                    y: {beginAtZero: true, ticks: {callback: v => num(v)}},
                    y1: {position: 'right', min: 0, max: 100, grid: {drawOnChartArea: false}, ticks: {callback: v => v + ' %'}},
                    x: {ticks: {autoSkip: false, maxRotation: 40}}
                },
                plugins: {
                    tooltip: {
                        callbacks: {
                            label: c => c.dataset.yAxisID === 'y1'
                                ? 'Cumul : ' + pct(c.parsed.y) : 'Défauts : ' + num(c.parsed.y)
                        }
                    }
                }
            }
        });
    };
})();
