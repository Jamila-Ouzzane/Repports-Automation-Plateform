package com.automation.reporting.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.automation.reporting.generator.SampleFileGenerator;
import com.automation.reporting.history.ReportOrigin;
import com.automation.reporting.history.StoredReport;
import com.automation.reporting.history.StoredReportRepository;
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ScheduleServiceTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    /** Tuesday, the only day with data. */
    private static final LocalDate DATA_DAY = LocalDate.of(2026, 12, 1);

    @TempDir
    Path dir;

    @MockitoBean
    JavaMailSender mailSender;

    @MockitoBean
    Clock clock;

    @Autowired
    ScheduleService scheduleService;

    @Autowired
    ReportScheduleRepository repository;

    @Autowired
    StoredReportRepository storedReports;

    @Autowired
    ImportService importService;

    @BeforeEach
    void setUp() throws Exception {
        when(clock.getZone()).thenReturn(ZONE);
        setNow(DATA_DAY.atTime(10, 0));
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        new SampleFileGenerator(42).generate(DATA_DAY, DATA_DAY, dir);
        importService.importFile(ImportFileType.PRODUCTION, "p.xlsx",
                Files.readAllBytes(dir.resolve("production_" + DATA_DAY + "_" + DATA_DAY + ".xlsx")), "test");
    }

    @Test
    void creationPlansTheNextSending() {
        ReportSchedule daily = scheduleService.create(daily("a@example.com"), "admin");
        assertThat(daily.getNextRunAt()).isEqualTo(at(DATA_DAY.plusDays(1).atTime(8, 0)));

        ReportSchedule weekly = scheduleService.create(new ScheduleRequest("Semaine", ReportType.QUALITE,
                ReportFormat.EXCEL, Frequency.WEEKLY, LocalTime.of(7, 0), DayOfWeek.MONDAY, 5,
                "a@example.com", true), "admin");
        assertThat(weekly.getNextRunAt()).isEqualTo(at(LocalDate.of(2026, 12, 7).atTime(7, 0)));
        assertThat(weekly.getDayOfMonth()).isNull();

        ReportSchedule off = scheduleService.create(new ScheduleRequest("Off", ReportType.QUALITE,
                ReportFormat.EXCEL, Frequency.DAILY, LocalTime.of(7, 0), null, null, "a@example.com", false), "admin");
        assertThat(off.getNextRunAt()).isNull();
    }

    @Test
    void dueSendingGeneratesStoresAndEmails() throws Exception {
        ReportSchedule schedule = scheduleService.create(daily("Chef@Example.com; b@example.com"), "admin");
        setNow(DATA_DAY.plusDays(1).atTime(8, 0, 30));

        assertThat(scheduleService.runDue()).isEqualTo(1);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getSubject()).isEqualTo("Rapport de production – Journée du 01/12/2026");
        assertThat(Arrays.stream(message.getAllRecipients()).map(Object::toString))
                .containsExactly("chef@example.com", "b@example.com");
        assertThat(attachments(message)).containsExactly("rapport-production_2026-12-01.pdf");

        assertThat(schedule.getLastStatus()).isEqualTo(RunStatus.ENVOYE);
        assertThat(schedule.getNextRunAt()).isEqualTo(at(DATA_DAY.plusDays(2).atTime(8, 0)));
        StoredReport stored = storedReports.findById(schedule.getLastReportId()).orElseThrow();
        assertThat(stored.getOrigin()).isEqualTo(ReportOrigin.PLANIFIE);
        assertThat(stored.getGeneratedBy()).isEqualTo(ScheduleService.SYSTEM_USER);

        // Nothing more is due
        assertThat(scheduleService.runDue()).isZero();
    }

    @Test
    void dayWithoutDataSendsNothing() {
        ReportSchedule schedule = scheduleService.create(daily("a@example.com"), "admin");
        setNow(DATA_DAY.plusDays(2).atTime(8, 1)); // covers 02/12, no data
        schedule.setNextRunAt(at(DATA_DAY.plusDays(2).atTime(8, 0)));

        scheduleService.runDue();

        verify(mailSender, never()).send(any(MimeMessage.class));
        assertThat(schedule.getLastStatus()).isEqualTo(RunStatus.AUCUNE_DONNEE);
        assertThat(schedule.getNextRunAt()).isEqualTo(at(DATA_DAY.plusDays(3).atTime(8, 0)));
    }

    @Test
    void mailFailureIsRecordedAndTheReportKept() {
        ReportSchedule schedule = scheduleService.create(daily("a@example.com"), "admin");
        doThrow(new MailSendException("Connection refused")).when(mailSender).send(any(MimeMessage.class));
        setNow(DATA_DAY.plusDays(1).atTime(9, 0));

        scheduleService.runDue();

        assertThat(schedule.getLastStatus()).isEqualTo(RunStatus.ECHEC);
        assertThat(schedule.getLastMessage()).contains("Connection refused");
        assertThat(schedule.getLastReportId()).isNotNull();
        assertThat(storedReports.findById(schedule.getLastReportId())).isPresent();
    }

    @Test
    void missedSendingIsDoneOnceForItsOwnDay() {
        ReportSchedule schedule = scheduleService.create(daily("a@example.com"), "admin");
        // Application stopped until two days later: one catch-up sending, for the planned day
        setNow(DATA_DAY.plusDays(3).atTime(15, 0));

        assertThat(scheduleService.runDue()).isEqualTo(1);

        assertThat(schedule.getLastStatus()).isEqualTo(RunStatus.ENVOYE);
        assertThat(storedReports.findById(schedule.getLastReportId()).orElseThrow().getPeriodFrom()).isEqualTo(DATA_DAY);
        assertThat(schedule.getNextRunAt()).isEqualTo(at(DATA_DAY.plusDays(4).atTime(8, 0)));
    }

    @Test
    void disabledSchedulesAreNotRun() {
        ReportSchedule schedule = scheduleService.create(daily("a@example.com"), "admin");
        scheduleService.setEnabled(schedule.getId(), false);
        setNow(DATA_DAY.plusDays(1).atTime(9, 0));

        assertThat(scheduleService.runDue()).isZero();
        assertThat(schedule.getNextRunAt()).isNull();

        scheduleService.setEnabled(schedule.getId(), true);
        assertThat(schedule.getNextRunAt()).isEqualTo(at(DATA_DAY.plusDays(2).atTime(8, 0)));
    }

    @Test
    void runNowKeepsThePlannedSending() {
        ReportSchedule schedule = scheduleService.create(daily("a@example.com"), "admin");
        Instant planned = schedule.getNextRunAt();
        setNow(DATA_DAY.plusDays(1).atTime(7, 0));

        assertThat(scheduleService.runNow(schedule.getId()).status()).isEqualTo(RunStatus.ENVOYE);
        assertThat(repository.findById(schedule.getId()).orElseThrow().getNextRunAt()).isEqualTo(planned);
    }

    @Test
    void invalidSchedulesAreRefused() {
        assertThatThrownBy(() -> scheduleService.create(daily("pas-une-adresse"), "admin"))
                .isInstanceOf(ScheduleException.class).hasMessageContaining("pas-une-adresse")
                .extracting("field").isEqualTo("recipients");
        assertThatThrownBy(() -> scheduleService.create(daily(" "), "admin"))
                .hasMessage("Au moins un destinataire");
        assertThatThrownBy(() -> scheduleService.create(new ScheduleRequest("Mois", ReportType.PRODUCTION,
                ReportFormat.PDF, Frequency.MONTHLY, LocalTime.of(8, 0), null, 31, "a@example.com", true), "admin"))
                .extracting("field").isEqualTo("dayOfMonth");
        assertThatThrownBy(() -> scheduleService.create(new ScheduleRequest(" ", ReportType.PRODUCTION,
                ReportFormat.PDF, Frequency.DAILY, LocalTime.of(8, 0), null, null, "a@example.com", true), "admin"))
                .extracting("field").isEqualTo("name");
    }

    @Test
    void recipientsAreCleanedUp() {
        assertThat(ScheduleService.parseRecipients("A@x.com, b@x.com;\n a@x.com  c@x.com"))
                .containsExactly("a@x.com", "b@x.com", "c@x.com");
    }

    private static ScheduleRequest daily(String recipients) {
        return new ScheduleRequest("Production quotidienne", ReportType.PRODUCTION, ReportFormat.PDF,
                Frequency.DAILY, LocalTime.of(8, 0), null, null, recipients, true);
    }

    private void setNow(LocalDateTime time) {
        when(clock.instant()).thenReturn(at(time));
    }

    private static Instant at(LocalDateTime time) {
        return time.atZone(ZONE).toInstant();
    }

    private static List<String> attachments(Part part) throws Exception {
        List<String> names = new ArrayList<>();
        if (Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) {
            names.add(part.getFileName());
        }
        if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart body = multipart.getBodyPart(i);
                names.addAll(attachments(body));
            }
        }
        return names;
    }
}
