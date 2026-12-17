package com.automation.reporting.erp;

import com.automation.reporting.data.Shift;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;

/**
 * Reads one value of an ERP row. Handles the usual forms of an IBM i database: CHAR columns padded
 * with spaces, and dates stored as numbers (YYYYMMDD, or CYYMMDD where C=1 means 20xx).
 */
final class ErpValues {

    private final ResultSet rs;
    private final int rowNumber;
    private final Map<String, Shift> shiftCodes;

    ErpValues(ResultSet rs, int rowNumber, Map<String, Shift> shiftCodes) {
        this.rs = rs;
        this.rowNumber = rowNumber;
        this.shiftCodes = shiftCodes;
    }

    String text(String column) throws SQLException {
        Object value = raw(column);
        if (value == null) {
            throw error(column, "valeur vide");
        }
        String text = value.toString().strip();
        if (text.isEmpty()) {
            throw error(column, "valeur vide");
        }
        return text;
    }

    int integer(String column) throws SQLException {
        Object value = raw(column);
        if (value == null) {
            throw error(column, "valeur vide");
        }
        BigDecimal number;
        try {
            number = value instanceof Number n ? new BigDecimal(n.toString()) : new BigDecimal(value.toString().strip());
        } catch (NumberFormatException e) {
            throw error(column, "nombre attendu, trouvé « " + value + " »");
        }
        if (number.signum() < 0) {
            throw error(column, "nombre négatif (" + number.toPlainString() + ")");
        }
        try {
            return number.setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
        } catch (ArithmeticException e) {
            throw error(column, "nombre trop grand (" + number.toPlainString() + ")");
        }
    }

    LocalDate date(String column) throws SQLException {
        Object value = raw(column);
        if (value == null) {
            throw error(column, "date vide");
        }
        LocalDate date = toDate(value);
        if (date == null) {
            throw error(column, "date illisible « " + value + " »");
        }
        return date;
    }

    Shift shift(String column) throws SQLException {
        String code = text(column);
        Shift mapped = shiftCodes.get(code.toUpperCase(Locale.ROOT));
        if (mapped != null) {
            return mapped;
        }
        for (Shift shift : Shift.values()) {
            if (shift.name().equalsIgnoreCase(code) || shift.label().equalsIgnoreCase(code)) {
                return shift;
            }
        }
        throw error(column, "équipe inconnue « " + code + " » (à déclarer dans app.erp.shift-codes)");
    }

    /** Dates as DATE/TIMESTAMP, "2026-12-01", 20261201 or 1261201 (CYYMMDD). Null if unreadable. */
    static LocalDate toDate(Object value) {
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof Timestamp t) {
            return t.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof LocalDateTime d) {
            return d.toLocalDate();
        }
        String text = value.toString().strip();
        if (text.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            try {
                return LocalDate.parse(text.substring(0, 10));
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        String digits = text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
        if (!digits.matches("\\d{6,8}")) {
            return null;
        }
        try {
            if (digits.length() == 8) {
                return LocalDate.of(Integer.parseInt(digits.substring(0, 4)), Integer.parseInt(digits.substring(4, 6)),
                        Integer.parseInt(digits.substring(6, 8)));
            }
            // CYYMMDD: century 0 = 19xx, 1 = 20xx (a leading 0 may have been dropped)
            String cyymmdd = digits.length() == 6 ? "0" + digits : digits;
            int year = 1900 + Integer.parseInt(cyymmdd.substring(0, 1)) * 100 + Integer.parseInt(cyymmdd.substring(1, 3));
            return LocalDate.of(year, Integer.parseInt(cyymmdd.substring(3, 5)), Integer.parseInt(cyymmdd.substring(5, 7)));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    private Object raw(String column) throws SQLException {
        try {
            return rs.getObject(column);
        } catch (SQLException e) {
            throw new ErpDataException("Colonne " + column + " absente du résultat de la requête ERP "
                    + "(vérifiez les noms de colonnes ou les alias AS " + column + ")", e);
        }
    }

    private ErpDataException error(String column, String problem) {
        return new ErpDataException("Ligne " + rowNumber + " du résultat ERP, colonne " + column + " : " + problem);
    }
}
