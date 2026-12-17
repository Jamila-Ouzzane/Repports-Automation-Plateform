package com.automation.reporting.web;

import java.text.NumberFormat;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * French number formatting for the pages, e.g. {@code ${@fmt.pct(f.qualityRate(), 2)}}.
 * Shows "—" when a value cannot be computed (null).
 */
@Component("fmt")
public class Formats {

    private static final String NONE = "—";

    /** 0.98734 with 2 decimals → "98,73 %". */
    public String pct(Double fraction, int decimals) {
        if (fraction == null) {
            return NONE;
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(decimals);
        format.setMaximumFractionDigits(decimals);
        return format.format(fraction * 100) + " %";
    }

    /** 55598 → "55 598". */
    public String num(Number value) {
        if (value == null) {
            return NONE;
        }
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value)
                .replace(' ', ' ').replace(' ', ' ');
    }

    /** Like {@link #num} with an explicit sign: +120, −35. */
    public String signed(Number value) {
        if (value == null) {
            return NONE;
        }
        long v = value.longValue();
        return (v > 0 ? "+" : v < 0 ? "−" : "") + num(Math.abs(v));
    }

    /** File size: 812 → "812 o", 245760 → "240 Ko", 3 250 000 → "3,1 Mo". */
    public String size(long bytes) {
        if (bytes < 1024) {
            return bytes + " o";
        }
        if (bytes < 1024 * 1024) {
            return num(Math.round(bytes / 1024.0)) + " Ko";
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMaximumFractionDigits(1);
        return format.format(bytes / (1024.0 * 1024.0)) + " Mo";
    }
}
