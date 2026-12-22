// Dashboard charts (Chart.js). The data comes from DashboardCharts.java; rates are in percent.
(function () {
    const SERIES = '#257de0';      // the one data colour
    const BELOW = '#dc3c3d';       // status "below target" (always named in the legend)
    const REFERENCE = '#666666';   // targets and objectives: dashed reference lines
    const INK_2 = '#5f6670';       // axis and legend text
    const GRID = '#eceef1';
    const AXIS = '#c2c2c2';

    const num = v => v == null ? '—' : Math.round(v).toLocaleString('fr-FR');
    const pct = v => v == null ? '—' : v.toLocaleString('fr-FR', {minimumFractionDigits: 1, maximumFractionDigits: 2}) + ' %';

    Chart.defaults.font.family = 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif';
    Chart.defaults.font.size = 12;
    Chart.defaults.color = INK_2;
    Chart.defaults.maintainAspectRatio = false;
    Chart.defaults.animation.duration = 400;
    Chart.defaults.plugins.legend.position = 'bottom';
    Chart.defaults.plugins.legend.align = 'start';
    Chart.defaults.plugins.legend.labels.boxWidth = 10;
    Chart.defaults.plugins.legend.labels.boxHeight = 10;
    Chart.defaults.plugins.legend.labels.padding = 14;
    Chart.defaults.plugins.tooltip.backgroundColor = '#191919';
    Chart.defaults.plugins.tooltip.padding = 10;
    Chart.defaults.plugins.tooltip.cornerRadius = 8;
    Chart.defaults.plugins.tooltip.boxPadding = 4;
    Chart.defaults.plugins.tooltip.usePointStyle = true;

    function draw(id, config) {
        const canvas = document.getElementById(id);
        if (canvas) {
            new Chart(canvas, config);
        }
    }

    /** Category axis: no vertical gridlines, horizontal labels thinned out when crowded. */
    function categoryAxis() {
        return {grid: {display: false}, border: {color: AXIS}, ticks: {maxRotation: 0, autoSkip: true, autoSkipPadding: 12}};
    }

    function valueAxis(extra) {
        return Object.assign({grid: {color: GRID}, border: {display: false}, ticks: {maxTicksLimit: 6}}, extra);
    }

    /** Bars: thin, rounded at the data end, square at the baseline. */
    function bars(label, values, colors) {
        return {label: label, data: values, backgroundColor: colors, borderRadius: 4, borderSkipped: 'start',
            maxBarThickness: 24, order: 2};
    }

    /** Dashed reference line (target, objective, limit) across the whole plot. */
    function referenceLine(label, values) {
        return {type: 'line', label: label, data: values, borderColor: REFERENCE, backgroundColor: REFERENCE,
            borderDash: [6, 4], borderWidth: 1.5, pointRadius: 0, pointHoverRadius: 0, fill: false, order: 1};
    }

    /** Axis range that shows the differences between rates close to 100 %. */
    function rateAxis(values, target) {
        const known = values.filter(v => v != null).concat([target]);
        const min = Math.min(...known);
        const max = Math.max(...known);
        const margin = Math.max((max - min) * 0.3, 0.5);
        return valueAxis({min: Math.max(0, Math.floor((min - margin) * 2) / 2), max: Math.min(100, Math.ceil((max + margin) * 2) / 2),
            ticks: {maxTicksLimit: 6, callback: v => pct(v)}});
    }

    function colorsBelow(values, target) {
        return values.map(v => v != null && v < target ? BELOW : SERIES);
    }

    /** Legend for rate bars: the series, "Sous la cible" when a bar is red, and the target line. */
    function statusLegend(seriesLabel, values, target) {
        return {
            labels: {
                generateLabels: () => {
                    const items = [{text: seriesLabel, fillStyle: SERIES, strokeStyle: SERIES, lineWidth: 0}];
                    if (values.some(v => v != null && v < target)) {
                        items.push({text: 'Sous la cible', fillStyle: BELOW, strokeStyle: BELOW, lineWidth: 0});
                    }
                    items.push({text: 'Cible ' + pct(target), fillStyle: 'transparent', strokeStyle: REFERENCE,
                        lineWidth: 1.5, lineDash: [4, 3]});
                    return items.map(i => Object.assign({fontColor: INK_2}, i));
                }
            },
            onClick: null
        };
    }

    function rateBarChart(id, seriesLabel, labels, values, target) {
        draw(id, {
            type: 'bar',
            data: {
                labels: labels,
                datasets: [
                    bars(seriesLabel, values, colorsBelow(values, target)),
                    referenceLine('Cible', Array(labels.length).fill(target))
                ]
            },
            options: {
                scales: {x: categoryAxis(), y: rateAxis(values, target)},
                plugins: {
                    legend: statusLegend(seriesLabel, values, target),
                    tooltip: {
                        filter: item => item.datasetIndex === 0,
                        callbacks: {
                            label: c => seriesLabel + ' : ' + pct(c.parsed.y),
                            afterLabel: c => c.parsed.y < target ? 'Sous la cible (' + pct(target) + ')' : 'Cible atteinte (' + pct(target) + ')'
                        }
                    }
                }
            }
        });
    }

    /**
     * Small trend charts of the forecasts: measured days (solid), forecast (dashed, same colour),
     * target (grey dashed). No axes: the values are in the table next to it, details in the tooltip.
     */
    window.drawForecasts = function (charts) {
        (charts || []).forEach((c, i) => {
            const limit = Array(c.labels.length).fill(c.limit);
            draw('forecast-' + i, {
                type: 'line',
                data: {
                    labels: c.labels,
                    datasets: [
                        {label: 'Mesuré', data: c.history, borderColor: SERIES, borderWidth: 2, pointRadius: 0,
                            pointHoverRadius: 4, tension: 0.2},
                        {label: 'Prévision', data: c.projection, borderColor: SERIES, borderDash: [4, 3], borderWidth: 2,
                            pointRadius: 0, pointHoverRadius: 4},
                        {label: (c.higherIsWorse ? 'Maximum ' : 'Cible ') + pct(c.limit), data: limit, borderColor: REFERENCE,
                            borderDash: [3, 3], borderWidth: 1, pointRadius: 0, pointHoverRadius: 0}
                    ]
                },
                options: {
                    animation: false,
                    layout: {padding: 2},
                    interaction: {mode: 'index', intersect: false},
                    scales: {x: {display: false}, y: {display: false, grace: '10%'}},
                    plugins: {
                        legend: {display: false},
                        tooltip: {
                            filter: item => item.raw != null && item.datasetIndex < 2,
                            callbacks: {label: item => item.dataset.label + ' : ' + pct(item.raw)}
                        }
                    }
                }
            });
        });
    };

    window.drawDashboard = function (data) {
        const periods = data.periods;
        // Change over time: a line (a wall of 30 bars is heavy to read); points shown when there are few periods
        draw('productionChart', {
            type: 'line',
            data: {
                labels: periods.labels,
                datasets: [
                    {label: 'Production', data: periods.produced, borderColor: SERIES, backgroundColor: SERIES,
                        borderWidth: 2, tension: 0.25, spanGaps: true, order: 2,
                        pointRadius: periods.labels.length > 16 ? 0 : 3, pointHoverRadius: 5,
                        pointHoverBorderColor: '#fff', pointHoverBorderWidth: 2},
                    Object.assign(referenceLine('Objectif', periods.target), {stepped: 'middle'})
                ]
            },
            options: {
                interaction: {mode: 'index', intersect: false},
                scales: {x: categoryAxis(), y: valueAxis({grace: '8%', ticks: {maxTicksLimit: 6, callback: v => num(v)}})},
                plugins: {
                    legend: {labels: {generateLabels: chart => Chart.defaults.plugins.legend.labels.generateLabels(chart)
                                .map(i => i.text === 'Objectif' ? Object.assign(i, {fillStyle: 'transparent', lineDash: [4, 3]}) : i)}},
                    tooltip: {callbacks: {label: c => c.dataset.label + ' : ' + num(c.parsed.y)}}
                }
            }
        });

        const shifts = data.shifts;
        rateBarChart('shiftChart', 'Réalisation', shifts.labels, shifts.achievement, data.achievementTarget);

        const lines = data.lines;
        rateBarChart('lineAchievementChart', 'Réalisation', lines.labels, lines.achievement, data.achievementTarget);
        rateBarChart('lineQualityChart', 'Taux de qualité', lines.labels, lines.quality, data.qualityTarget);

        // Maximum defect rate allowed by the quality target, e.g. 100 − 98.5 = 1.5 %
        const maxDefectRate = Math.round((100 - data.qualityTarget) * 100) / 100;
        draw('defectRateChart', {
            type: 'line',
            data: {
                labels: periods.labels,
                datasets: [
                    {label: 'Taux de défaut', data: periods.defectRate, borderColor: SERIES, backgroundColor: 'rgba(37,125,224,0.10)',
                        fill: 'origin', borderWidth: 2, pointRadius: 0, pointHoverRadius: 5, pointHoverBorderColor: '#fff',
                        pointHoverBorderWidth: 2, tension: 0.25, spanGaps: true, order: 2},
                    referenceLine('Maximum ' + pct(maxDefectRate), Array(periods.labels.length).fill(maxDefectRate))
                ]
            },
            options: {
                interaction: {mode: 'index', intersect: false},
                scales: {x: categoryAxis(), y: valueAxis({beginAtZero: true, ticks: {maxTicksLimit: 6, callback: v => pct(v)}})},
                plugins: {
                    legend: {labels: {generateLabels: chart => Chart.defaults.plugins.legend.labels.generateLabels(chart)
                                .map(i => i.datasetIndex === 1 ? Object.assign(i, {fillStyle: 'transparent', lineDash: [4, 3]})
                                    : Object.assign(i, {fillStyle: SERIES}))}},
                    tooltip: {
                        filter: item => item.datasetIndex === 0,
                        callbacks: {
                            label: c => 'Taux de défaut : ' + pct(c.parsed.y),
                            afterLabel: c => c.parsed.y > maxDefectRate ? 'Au-dessus du maximum (' + pct(maxDefectRate) + ')' : ''
                        }
                    }
                }
            }
        });

        // Pareto as horizontal bars (readable labels, one axis); the cumulative share is in the tooltip
        const pareto = data.pareto;
        draw('paretoChart', {
            type: 'bar',
            data: {labels: pareto.labels, datasets: [bars('Défauts', pareto.counts, SERIES)]},
            options: {
                indexAxis: 'y',
                scales: {
                    y: {grid: {display: false}, border: {color: AXIS}, ticks: {color: '#191919', autoSkip: false}},
                    x: valueAxis({beginAtZero: true, ticks: {maxTicksLimit: 6, callback: v => num(v)}})
                },
                plugins: {
                    legend: {display: false},
                    tooltip: {
                        callbacks: {
                            label: c => 'Défauts : ' + num(c.parsed.x),
                            afterLabel: c => 'Cumul : ' + pct(pareto.cumulative[c.dataIndex])
                        }
                    }
                }
            }
        });
    };
})();
