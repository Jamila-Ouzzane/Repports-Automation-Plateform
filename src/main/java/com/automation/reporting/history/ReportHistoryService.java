package com.automation.reporting.history;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportService;
import com.automation.reporting.report.ReportService.GeneratedReport;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates reports and keeps them: the file goes to the storage folder, its description to the
 * database. Users only see the report types they are allowed.
 */
@Service
@EnableConfigurationProperties(ReportStorageProperties.class)
public class ReportHistoryService {

    public static final int PAGE_SIZE = 20;

    private static final Logger log = LoggerFactory.getLogger(ReportHistoryService.class);
    private static final DateTimeFormatter FOLDER = DateTimeFormatter.ofPattern("yyyy/MM");

    private final ReportService reportService;
    private final StoredReportRepository repository;
    private final Path storageDir;

    public ReportHistoryService(ReportService reportService, StoredReportRepository repository,
                                ReportStorageProperties properties) {
        this.reportService = reportService;
        this.repository = repository;
        this.storageDir = properties.storageDir().toAbsolutePath().normalize();
    }

    /** Thrown when the file of a stored report is no longer on disk. */
    public static class ReportFileMissingException extends RuntimeException {
        public ReportFileMissingException(StoredReport report, Throwable cause) {
            super("Fichier introuvable pour le rapport " + report.getId() + " : " + report.getStoragePath(), cause);
        }
    }

    /** A report just generated and stored. */
    public record Result(StoredReport entry, GeneratedReport report) {
    }

    /**
     * Generates a report and adds it to the history.
     *
     * @throws ReportService.ReportRequestException if the request cannot give a report (nothing is
     *         written then, so a calling transaction can go on)
     */
    @Transactional(noRollbackFor = ReportService.ReportRequestException.class)
    public Result generateAndStore(ReportType type, LocalDate from, LocalDate to, ReportFormat format,
                                   String username, String displayName, ReportOrigin origin) {
        GeneratedReport report = reportService.generate(type, from, to, format, displayName);
        Instant now = Instant.now();
        String relative = FOLDER.format(now.atZone(ZoneId.systemDefault())) + "/"
                + UUID.randomUUID() + "." + format.extension();
        Path file = resolve(relative);
        write(file, report.bytes());
        try {
            StoredReport entry = repository.save(new StoredReport(type, format, from, to, report.filename(),
                    relative, report.bytes().length, now, username, displayName, origin));
            return new Result(entry, report);
        } catch (RuntimeException e) {
            deleteQuietly(file);
            throw e;
        }
    }

    /** Stored reports the user may see, most recent first. Null filters are ignored. */
    @Transactional(readOnly = true)
    public Page<StoredReport> search(AppUser viewer, ReportType type, ReportFormat format,
                                     LocalDate from, LocalDate to, int page) {
        PageRequest request = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "generatedAt", "id"));
        List<ReportType> visible = visibleTypes(viewer);
        if (visible.isEmpty() || (type != null && !viewer.canView(type))) {
            return Page.empty(request);
        }
        Specification<StoredReport> spec = StoredReportRepository.typeIn(visible);
        if (type != null) {
            spec = spec.and(StoredReportRepository.typeIs(type));
        }
        if (format != null) {
            spec = spec.and(StoredReportRepository.formatIs(format));
        }
        if (from != null) {
            spec = spec.and(StoredReportRepository.coversAfter(from));
        }
        if (to != null) {
            spec = spec.and(StoredReportRepository.coversBefore(to));
        }
        return repository.findAll(spec, request);
    }

    /** The report, if it exists and the user may see its type. */
    @Transactional(readOnly = true)
    public Optional<StoredReport> findVisible(long id, AppUser viewer) {
        return repository.findById(id).filter(r -> viewer.canView(r.getType()));
    }

    public byte[] read(StoredReport report) {
        try {
            return Files.readAllBytes(resolve(report.getStoragePath()));
        } catch (IOException e) {
            throw new ReportFileMissingException(report, e);
        }
    }

    /** Removes a report from the history, and its file. */
    @Transactional
    public void delete(long id) {
        repository.findById(id).ifPresent(report -> {
            repository.delete(report);
            deleteQuietly(resolve(report.getStoragePath()));
        });
    }

    public static List<ReportType> visibleTypes(AppUser viewer) {
        return Arrays.stream(ReportType.values()).filter(viewer::canView).toList();
    }

    private Path resolve(String relative) {
        Path file = storageDir.resolve(relative).normalize();
        if (!file.startsWith(storageDir)) {
            throw new IllegalArgumentException("Chemin en dehors du dossier des rapports : " + relative);
        }
        return file;
    }

    private static void write(Path file, byte[] bytes) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "report", ".tmp");
            Files.write(temp, bytes);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible d'enregistrer le rapport dans " + file, e);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete report file {}", file, e);
        }
    }
}
