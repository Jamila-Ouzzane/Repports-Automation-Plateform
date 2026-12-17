package com.automation.reporting.schedule;

import com.automation.reporting.history.ReportHistoryService;
import com.automation.reporting.history.ReportOrigin;
import com.automation.reporting.report.ReportService.ReportRequestException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Automatic sendings: saving the schedules, running the ones that are due, and recording the
 * result. A sending generates the report (kept in the history) and emails it.
 */
@Service
@EnableConfigurationProperties(MailProperties.class)
public class ScheduleService {

    public static final String SYSTEM_USER = "système";
    public static final String SYSTEM_NAME = "Envoi automatique";
    public static final int MAX_RECIPIENTS = 50;

    private static final Logger log = LoggerFactory.getLogger(ScheduleService.class);

    private final ReportScheduleRepository repository;
    private final ReportHistoryService history;
    private final ReportMailer mailer;
    private final Clock clock;

    public ScheduleService(ReportScheduleRepository repository, ReportHistoryService history,
                           ReportMailer mailer, Clock clock) {
        this.repository = repository;
        this.history = history;
        this.mailer = mailer;
        this.clock = clock;
    }

    /** Outcome of one sending. */
    public record RunResult(RunStatus status, String message, Long reportId) {
    }

    @Transactional(readOnly = true)
    public List<ReportSchedule> findAll() {
        return repository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public ReportSchedule get(long id) {
        return repository.findById(id).orElseThrow(() -> new ScheduleException(null, "Envoi planifié introuvable"));
    }

    @Transactional
    public ReportSchedule create(ScheduleRequest request, String createdBy) {
        ReportSchedule schedule = new ReportSchedule(createdBy);
        apply(schedule, request);
        return repository.save(schedule);
    }

    @Transactional
    public ReportSchedule update(long id, ScheduleRequest request) {
        ReportSchedule schedule = get(id);
        apply(schedule, request);
        return schedule;
    }

    @Transactional
    public void setEnabled(long id, boolean enabled) {
        ReportSchedule schedule = get(id);
        schedule.setEnabled(enabled);
        schedule.setNextRunAt(enabled ? nextRun(schedule) : null);
    }

    @Transactional
    public void delete(long id) {
        repository.deleteById(id);
    }

    /** Runs every enabled schedule whose time has come. Called every minute by {@link SchedulePoller}. */
    public int runDue() {
        List<Long> due = repository.findDueIds(clock.instant());
        for (Long id : due) {
            repository.findById(id).ifPresent(schedule -> {
                // Period computed from the planned day, so a sending caught up after a restart
                // still covers the right period
                LocalDate runDay = LocalDateTime.ofInstant(schedule.getNextRunAt(), clock.getZone()).toLocalDate();
                RunResult result = run(schedule, runDay);
                schedule.setNextRunAt(nextRun(schedule));
                repository.save(schedule);
                log.info("Scheduled sending '{}' ({}): {} {}", schedule.getName(), id, result.status(),
                        result.message());
            });
        }
        return due.size();
    }

    /** Sends a schedule now, for the period it would cover today. The next planned sending is kept. */
    public RunResult runNow(long id) {
        ReportSchedule schedule = get(id);
        RunResult result = run(schedule, LocalDate.now(clock));
        repository.save(schedule);
        return result;
    }

    private RunResult run(ReportSchedule schedule, LocalDate runDay) {
        LocalDate[] period = schedule.getFrequency().period(runDay);
        RunResult result;
        try {
            var generated = history.generateAndStore(schedule.getType(), period[0], period[1], schedule.getFormat(),
                    SYSTEM_USER, SYSTEM_NAME, ReportOrigin.PLANIFIE);
            Long reportId = generated.entry().getId();
            try {
                mailer.send(schedule.getRecipients(), generated.report());
                result = new RunResult(RunStatus.ENVOYE, "Envoyé à " + schedule.getRecipients().size()
                        + " destinataire(s) : " + generated.report().filename(), reportId);
            } catch (MailException e) {
                log.error("Email of schedule {} failed", schedule.getId(), e);
                result = new RunResult(RunStatus.ECHEC, "Rapport généré mais l’e-mail n’a pas pu être envoyé : "
                        + rootMessage(e), reportId);
            }
        } catch (ReportRequestException e) {
            // E.g. a Sunday, or files not imported yet: nothing is sent
            result = new RunResult(RunStatus.AUCUNE_DONNEE, e.getMessage() + " Aucun e-mail envoyé.", null);
        } catch (RuntimeException e) {
            log.error("Schedule {} failed", schedule.getId(), e);
            result = new RunResult(RunStatus.ECHEC, "Erreur lors de la génération : " + rootMessage(e), null);
        }
        schedule.recordRun(clock.instant(), result.status(), result.message(), result.reportId());
        return result;
    }

    private void apply(ReportSchedule schedule, ScheduleRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new ScheduleException("name", "Nom obligatoire");
        }
        if (request.name().strip().length() > 100) {
            throw new ScheduleException("name", "100 caractères maximum");
        }
        if (request.type() == null) {
            throw new ScheduleException("type", "Type de rapport obligatoire");
        }
        if (request.format() == null) {
            throw new ScheduleException("format", "Format obligatoire");
        }
        if (request.frequency() == null) {
            throw new ScheduleException("frequency", "Fréquence obligatoire");
        }
        if (request.time() == null) {
            throw new ScheduleException("time", "Heure obligatoire");
        }
        if (request.frequency() == Frequency.WEEKLY && request.dayOfWeek() == null) {
            throw new ScheduleException("dayOfWeek", "Jour de la semaine obligatoire");
        }
        if (request.frequency() == Frequency.MONTHLY
                && (request.dayOfMonth() == null || request.dayOfMonth() < 1 || request.dayOfMonth() > 28)) {
            throw new ScheduleException("dayOfMonth", "Jour du mois entre 1 et 28");
        }
        List<String> recipients = parseRecipients(request.recipients());

        schedule.setName(request.name().strip());
        schedule.setType(request.type());
        schedule.setFormat(request.format());
        schedule.setFrequency(request.frequency());
        schedule.setTime(request.time().withSecond(0).withNano(0));
        schedule.setDayOfWeek(request.frequency() == Frequency.WEEKLY ? request.dayOfWeek() : null);
        schedule.setDayOfMonth(request.frequency() == Frequency.MONTHLY ? request.dayOfMonth() : null);
        schedule.setRecipients(recipients);
        schedule.setEnabled(request.enabled());
        schedule.setNextRunAt(request.enabled() ? nextRun(schedule) : null);
    }

    /** Splits on commas, semicolons, spaces and lines; checks each address; removes duplicates. */
    static List<String> parseRecipients(String text) {
        Set<String> addresses = new LinkedHashSet<>();
        if (text != null) {
            for (String part : text.split("[,;\\s]+")) {
                if (part.isBlank()) {
                    continue;
                }
                String address = part.strip().toLowerCase();
                try {
                    new InternetAddress(address, true);
                } catch (AddressException e) {
                    throw new ScheduleException("recipients", "Adresse invalide : " + part.strip());
                }
                if (!address.matches("[^@\\s]+@[^@\\s]+")) {
                    throw new ScheduleException("recipients", "Adresse invalide : " + part.strip());
                }
                addresses.add(address);
            }
        }
        if (addresses.isEmpty()) {
            throw new ScheduleException("recipients", "Au moins un destinataire");
        }
        if (addresses.size() > MAX_RECIPIENTS) {
            throw new ScheduleException("recipients", MAX_RECIPIENTS + " destinataires maximum");
        }
        return new ArrayList<>(addresses);
    }

    private Instant nextRun(ReportSchedule schedule) {
        ZonedDateTime next = schedule.cron().next(ZonedDateTime.now(clock));
        return next == null ? null : next.toInstant();
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
