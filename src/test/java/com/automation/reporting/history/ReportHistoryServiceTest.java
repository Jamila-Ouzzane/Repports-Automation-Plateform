package com.automation.reporting.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.automation.reporting.generator.SampleFileGenerator;
import com.automation.reporting.history.ReportHistoryService.ReportFileMissingException;
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportService.ReportRequestException;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.Role;
import com.automation.reporting.user.UserService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ReportHistoryServiceTest {

    private static final LocalDate MON = LocalDate.of(2026, 11, 2);
    private static final LocalDate SAT = LocalDate.of(2026, 11, 7);

    @TempDir
    Path dir;

    @Autowired
    ReportHistoryService history;

    @Autowired
    StoredReportRepository repository;

    @Autowired
    ImportService importService;

    @Autowired
    UserService userService;

    @Autowired
    ReportStorageProperties storage;

    AppUser admin;
    AppUser productionOnly;

    @BeforeEach
    void setUp() throws Exception {
        new SampleFileGenerator(42).generate(MON, SAT, dir);
        importService.importFile(ImportFileType.PRODUCTION, "p.xlsx",
                Files.readAllBytes(dir.resolve("production_" + MON + "_" + SAT + ".xlsx")), "test");
        admin = userService.create("h.admin", "Admin Historique", null, Role.ADMIN, Set.of(), "motdepasse");
        productionOnly = userService.create("h.prod", "Opérateur", null, Role.EMPLOYE,
                Set.of(ReportType.PRODUCTION), "motdepasse");
    }

    @Test
    void storesTheFileAndItsDescription() {
        var result = history.generateAndStore(ReportType.PRODUCTION, MON, SAT, ReportFormat.PDF,
                "h.admin", "Admin Historique", ReportOrigin.MANUEL);

        StoredReport entry = repository.findById(result.entry().getId()).orElseThrow();
        assertThat(entry.getFilename()).isEqualTo("rapport-production_2026-11-02_2026-11-07.pdf");
        assertThat(entry.getGeneratedBy()).isEqualTo("h.admin");
        assertThat(entry.getSizeBytes()).isEqualTo(result.report().bytes().length);
        assertThat(storage.storageDir().resolve(entry.getStoragePath())).exists();
        assertThat(history.read(entry)).isEqualTo(result.report().bytes());
    }

    @Test
    void failedRequestsAreNotStored() {
        long before = repository.count();
        assertThatThrownBy(() -> history.generateAndStore(ReportType.PRODUCTION, LocalDate.of(2020, 1, 1),
                LocalDate.of(2020, 1, 2), ReportFormat.PDF, "h.admin", "Admin", ReportOrigin.MANUEL))
                .isInstanceOf(ReportRequestException.class);
        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void usersOnlySeeTheirReportTypes() {
        StoredReport production = store(ReportType.PRODUCTION, MON, SAT, ReportFormat.PDF);
        StoredReport quality = store(ReportType.QUALITE, MON, SAT, ReportFormat.EXCEL);

        assertThat(ids(history.search(admin, null, null, null, null, 0)))
                .contains(production.getId(), quality.getId());
        assertThat(ids(history.search(productionOnly, null, null, null, null, 0)))
                .contains(production.getId()).doesNotContain(quality.getId());
        assertThat(history.search(productionOnly, ReportType.QUALITE, null, null, null, 0)).isEmpty();
        assertThat(history.findVisible(quality.getId(), productionOnly)).isEmpty();
        assertThat(history.findVisible(production.getId(), productionOnly)).isPresent();
    }

    @Test
    void filtersOnTypeFormatAndPeriod() {
        StoredReport week = store(ReportType.PRODUCTION, MON, SAT, ReportFormat.PDF);
        StoredReport monday = store(ReportType.PRODUCTION, MON, MON, ReportFormat.EXCEL);
        StoredReport quality = store(ReportType.QUALITE, SAT, SAT, ReportFormat.PDF);

        assertThat(ids(history.search(admin, null, ReportFormat.EXCEL, null, null, 0)))
                .contains(monday.getId()).doesNotContain(week.getId(), quality.getId());
        assertThat(ids(history.search(admin, ReportType.QUALITE, null, null, null, 0)))
                .contains(quality.getId()).doesNotContain(week.getId(), monday.getId());
        // The period filter keeps the reports that cover at least one day of the interval
        assertThat(ids(history.search(admin, null, null, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), 0)))
                .contains(week.getId()).doesNotContain(monday.getId(), quality.getId());
        // Most recent first
        assertThat(ids(history.search(admin, null, null, MON, SAT, 0)))
                .containsSubsequence(quality.getId(), monday.getId(), week.getId());
    }

    @Test
    void deleteRemovesTheFile() {
        StoredReport report = store(ReportType.PRODUCTION, MON, MON, ReportFormat.EXCEL);
        Path file = storage.storageDir().resolve(report.getStoragePath());

        history.delete(report.getId());

        assertThat(repository.findById(report.getId())).isEmpty();
        assertThat(file).doesNotExist();
    }

    @Test
    void missingFileGivesAClearError() throws Exception {
        StoredReport report = store(ReportType.PRODUCTION, MON, MON, ReportFormat.EXCEL);
        Files.delete(storage.storageDir().resolve(report.getStoragePath()));

        assertThatThrownBy(() -> history.read(report)).isInstanceOf(ReportFileMissingException.class);
    }

    private StoredReport store(ReportType type, LocalDate from, LocalDate to, ReportFormat format) {
        return history.generateAndStore(type, from, to, format, "h.admin", "Admin Historique", ReportOrigin.MANUEL)
                .entry();
    }

    private static List<Long> ids(Page<StoredReport> page) {
        return page.getContent().stream().map(StoredReport::getId).toList();
    }
}
