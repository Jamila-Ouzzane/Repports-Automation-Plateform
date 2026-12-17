package com.automation.reporting.report;

import com.automation.reporting.report.ReportContent.Chart;
import com.automation.reporting.report.ReportContent.ChartKind;
import com.automation.reporting.report.ReportContent.Series;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.CategoryLabelPositions;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.plot.ValueMarker;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.LineAndShapeRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.chart.ui.RectangleInsets;
import org.jfree.data.category.DefaultCategoryDataset;

/** Draws a {@link Chart} as an image for the PDF reports. */
public final class ChartRenderer {

    /** Series colours: production / main value, then target / comparison. */
    private static final Color[] COLORS = {new Color(0x1F, 0x4E, 0x8C), new Color(0xA9, 0xB4, 0xC2)};
    private static final Color TARGET = new Color(0xB4, 0x23, 0x18);
    private static final Color GRID = new Color(0xE3, 0xE7, 0xEC);
    private static final Font FONT = new Font("SansSerif", Font.PLAIN, 11);

    /** Drawn larger than shown in the PDF, so the chart stays sharp when printed. */
    private static final int SCALE = 3;

    private ChartRenderer() {
    }

    public static BufferedImage render(Chart chart, int width, int height) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (Series series : chart.series()) {
            for (int i = 0; i < chart.categories().size(); i++) {
                Number value = series.values().get(i);
                dataset.addValue(value == null ? null : value.doubleValue(), series.name(), chart.categories().get(i));
            }
        }

        JFreeChart jfree = chart.kind() == ChartKind.LINE
                ? ChartFactory.createLineChart(null, null, chart.valueAxis(), dataset, PlotOrientation.VERTICAL,
                chart.series().size() > 1, false, false)
                : ChartFactory.createBarChart(null, null, chart.valueAxis(), dataset, PlotOrientation.VERTICAL,
                chart.series().size() > 1, false, false);
        style(jfree, chart);

        BufferedImage image = new BufferedImage(width * SCALE, height * SCALE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.scale(SCALE, SCALE);
        jfree.draw(g, new java.awt.geom.Rectangle2D.Double(0, 0, width, height));
        g.dispose();
        return image;
    }

    private static void style(JFreeChart jfree, Chart chart) {
        jfree.setBackgroundPaint(Color.WHITE);
        jfree.setAntiAlias(true);
        if (jfree.getLegend() != null) {
            jfree.getLegend().setItemFont(FONT);
            jfree.getLegend().setFrame(org.jfree.chart.block.BlockBorder.NONE);
        }

        CategoryPlot plot = jfree.getCategoryPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setOutlineVisible(false);
        plot.setRangeGridlinePaint(GRID);
        plot.setRangeGridlineStroke(new BasicStroke(1f));
        plot.setInsets(new RectangleInsets(8, 4, 4, 8));

        CategoryAxis domain = plot.getDomainAxis();
        domain.setTickLabelFont(FONT);
        domain.setAxisLineVisible(false);
        domain.setTickMarksVisible(false);
        if (chart.categories().size() > 12) {
            domain.setCategoryLabelPositions(CategoryLabelPositions.UP_45);
        } else {
            // Long names (defect types) wrap on two lines instead of being cut
            domain.setMaximumCategoryLabelLines(3);
            domain.setMaximumCategoryLabelWidthRatio(1.3f);
        }

        NumberAxis range = (NumberAxis) plot.getRangeAxis();
        range.setTickLabelFont(FONT);
        range.setLabelFont(FONT);
        range.setAxisLineVisible(false);
        range.setTickMarksVisible(false);
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        NumberFormat format = chart.percent()
                ? new DecimalFormat("0.0 %", symbols)
                : new DecimalFormat("#,##0", symbols);
        range.setNumberFormatOverride(format);
        if (chart.percent() || chart.kind() == ChartKind.LINE) {
            zoomOnValues(range, chart);
        }

        if (chart.target() != null) {
            ValueMarker marker = new ValueMarker(chart.target(), TARGET,
                    new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{6, 4}, 0));
            marker.setLabel("Cible " + format.format(chart.target()));
            marker.setLabelFont(FONT);
            marker.setLabelPaint(TARGET);
            marker.setLabelBackgroundColor(new Color(255, 255, 255, 0));
            marker.setLabelAnchor(org.jfree.chart.ui.RectangleAnchor.TOP_LEFT);
            marker.setLabelTextAnchor(org.jfree.chart.ui.TextAnchor.BOTTOM_LEFT);
            plot.addRangeMarker(marker);
        }

        if (plot.getRenderer() instanceof BarRenderer bars) {
            bars.setBarPainter(new StandardBarPainter());
            bars.setShadowVisible(false);
            bars.setDrawBarOutline(false);
            bars.setItemMargin(0.05);
            bars.setMaximumBarWidth(0.12);
        } else if (plot.getRenderer() instanceof LineAndShapeRenderer lines) {
            lines.setDefaultShapesVisible(true);
            for (int i = 0; i < chart.series().size(); i++) {
                lines.setSeriesStroke(i, new BasicStroke(2f));
            }
        }
        for (int i = 0; i < chart.series().size(); i++) {
            plot.getRenderer().setSeriesPaint(i, COLORS[i % COLORS.length]);
        }
    }

    /**
     * Rates close to 100 % and daily trends are unreadable on an axis starting at 0:
     * show only the useful range. Bar charts of quantities keep their zero.
     */
    private static void zoomOnValues(NumberAxis range, Chart chart) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Series s : chart.series()) {
            for (Number n : s.values()) {
                if (n != null) {
                    min = Math.min(min, n.doubleValue());
                    max = Math.max(max, n.doubleValue());
                }
            }
        }
        if (chart.target() != null) {
            min = Math.min(min, chart.target());
            max = Math.max(max, chart.target());
        }
        if (min == Double.MAX_VALUE) {
            return;
        }
        double margin = chart.percent() ? Math.max((max - min) * 0.25, 0.002) : Math.max((max - min) * 0.25, max * 0.02);
        range.setAutoRangeIncludesZero(false);
        double upper = chart.percent() ? Math.min(1, max + margin) : max + margin;
        range.setRange(Math.max(0, min - margin), upper);
    }
}
