package com.automation.reporting.generator;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/**
 * Command line entry point for the sample data generator.
 *
 * <pre>
 * ./mvnw compile exec:java -Dexec.args="--from 2026-11-01 --to 2026-11-30 --out sample-data --seed 42"
 * </pre>
 * All arguments are optional. By default: the previous calendar month, into ./sample-data, seed 42.
 */
public final class GeneratorCli {

    private GeneratorCli() {
    }

    public static void main(String[] args) throws Exception {
        LocalDate firstOfThisMonth = LocalDate.now().withDayOfMonth(1);
        LocalDate from = firstOfThisMonth.minusMonths(1);
        LocalDate to = firstOfThisMonth.minusDays(1);
        Path out = Path.of("sample-data");
        long seed = 42;

        for (int i = 0; i < args.length; i++) {
            String value = i + 1 < args.length ? args[i + 1] : null;
            switch (args[i]) {
                case "--from" -> from = LocalDate.parse(require(args[i], value));
                case "--to" -> to = LocalDate.parse(require(args[i], value));
                case "--out" -> out = Path.of(require(args[i], value));
                case "--seed" -> seed = Long.parseLong(require(args[i], value));
                default -> throw new IllegalArgumentException("Option inconnue : " + args[i]
                        + " (options : --from AAAA-MM-JJ --to AAAA-MM-JJ --out DOSSIER --seed N)");
            }
            i++;
        }

        List<Path> files = new SampleFileGenerator(seed).generate(from, to, out);
        System.out.println("Données simulées du " + from + " au " + to + " (seed " + seed + ") :");
        files.forEach(f -> System.out.println("  " + f));
    }

    private static String require(String option, String value) {
        if (value == null) {
            throw new IllegalArgumentException("Valeur manquante pour " + option);
        }
        return value;
    }
}
