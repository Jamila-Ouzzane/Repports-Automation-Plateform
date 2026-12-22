# Plateforme d'automatisation de génération de rapports industriels

Spring Boot web application that reads production data (imported Excel files or the company ERP),
calculates KPIs, generates PDF/Excel reports, shows a dashboard, keeps a report history and emails
reports on a schedule. It also points out the **unusual days** of each line and **forecasts** the lines
that are drifting, each time with a suggested action. Users: administrators, managers and employees,
each with their own rights.

**Stack:** Java 21, Spring Boot 4 (MVC, Security, Data JPA, Mail, Scheduling), Thymeleaf, Bootstrap 5,
Chart.js, Apache POI (Excel), JasperReports (PDF), Flyway, H2 (dev) / PostgreSQL (prod), jt400 (ERP),
Docker Compose, JUnit 5.

| Document | For |
|---|---|
| [docs/guide-utilisateur.md](docs/guide-utilisateur.md) | users (French): how to use the platform |
| [docs/erp-integration.md](docs/erp-integration.md) | the IT team (French): connecting the ERP |
| [docs/data-schema.md](docs/data-schema.md) | input files, validation rules, simulation |
| [docs/kpi.md](docs/kpi.md) | indicator formulas and targets |
| [docs/anomalies.md](docs/anomalies.md) | anomaly detection: method, settings |
| [docs/forecasts.md](docs/forecasts.md) | forecasts: method, settings, measured false alerts |

> The company's data is confidential: the project runs on **simulated data**.
> See [docs/data-schema.md](docs/data-schema.md) for the format and how to switch to the real one.

## Requirements

- Development: Java 21, nothing else (`mvnw` downloads Maven automatically).
- Deployment: Docker, or Java 21 + PostgreSQL. The application works without internet access
  (Bootstrap and Chart.js are served by the application itself).

## Commands

Use `./mvnw` in Git Bash, `.\mvnw.cmd` in PowerShell.

```bash
# Run the tests
./mvnw test

# Start the app on http://localhost:8080
./mvnw spring-boot:run

# Demo on simulated data (no import needed, no email sent)
./mvnw spring-boot:run -Dspring-boot.run.arguments="--app.datasource.mode=mock --app.schedules.enabled=false"

# Build the application jar (target/reporting-0.0.1-SNAPSHOT.jar)
./mvnw package

# Generate sample Excel files into ./sample-data
# (all options are optional; by default: last month, seed 42)
./mvnw compile exec:java -Dexec.args="--from 2026-11-01 --to 2026-11-30 --out sample-data --seed 42"
```

Users are stored in the database. In dev, the first start creates:

| User | Password | Role | Reports |
|---|---|---|---|
| admin | admin | Administrateur | all |
| manager | manager | Responsable | production, qualité |
| employe | employe | Employé | production |

Administrators manage accounts in **Administration › Utilisateurs**; every user can change their password
by clicking their name in the top bar. Accounts are disabled, never deleted, so the report
history keeps track of who generated what.

In prod, only the first administrator is created: set `APP_ADMIN_PASSWORD`, or leave it
empty and read the generated password in the logs at first start.

Local tools in dev: H2 console at `/h2-console` (JDBC URL `jdbc:h2:file:./data/reporting`, user `sa`),
Mailpit at http://localhost:8025 after `docker compose up -d mailpit`.

## Deployment

### With Docker Compose

```bash
# Settings in a .env file next to docker-compose.yml (not committed):
#   DB_PASSWORD=...  APP_ADMIN_PASSWORD=...  APP_BASE_URL=http://server:8080  TZ=Africa/Casablanca
docker compose up -d --build
```

This starts the application (built from the `Dockerfile`, `prod` profile), PostgreSQL and Mailpit.
For real emails, replace `SMTP_HOST`/`SMTP_PORT` in `docker-compose.yml` with the company SMTP
server (and add `SMTP_USER`/`SMTP_PASSWORD` if it needs a login). The generated report files are in
the `reports` volume, the database in `pgdata`.

### Without Docker

1. Create a PostgreSQL database and user.
2. `./mvnw package`, copy `target/reporting-0.0.1-SNAPSHOT.jar` to the server.
3. Set the environment variables (table below) and run
   `java -jar reporting-0.0.1-SNAPSHOT.jar` with `SPRING_PROFILES_ACTIVE=prod`.
   Run it as a service (systemd, or a Windows service with WinSW / NSSM).

| Variable | Required | Meaning |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | yes | `prod` |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | yes | PostgreSQL, e.g. `jdbc:postgresql://localhost:5432/reporting` |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD` | for emails | Mail server |
| `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD` | first start | First administrator (empty password: random, written in the logs) |
| `APP_BASE_URL` | recommended | Address of the platform, for the link in the emails |
| `APP_MAIL_FROM` | recommended | Sender of the emails |
| `APP_REPORTS_DIR` | recommended | Folder of the generated reports (default `./data/reports`) |
| `APP_DATASOURCE_MODE` | no | `excel` (default), `erp`, or `mock` for a demo |
| `ERP_URL`, `ERP_USER`, `ERP_PASSWORD` | for the ERP | See [docs/erp-integration.md](docs/erp-integration.md) |
| `APP_SCHEDULES_ENABLED` | no | `false` on a test copy, so that it sends no emails |
| `TZ` | recommended | Time zone of the scheduled sendings, e.g. `Africa/Casablanca` |

### Database, backups, updates

- The schema is created and updated by **Flyway** (`src/main/resources/db/migration`) at startup;
  Hibernate only checks it. A change to the entities needs a new `V2__...sql` file.
- **Back up together** the PostgreSQL database (`pg_dump`) and the report folder
  (`APP_REPORTS_DIR` / the `reports` volume).
- Update: stop, replace the jar (or `docker compose up -d --build`), start. Migrations run on their own.
- `/actuator/health` answers `{"status":"UP"}` for monitoring (no details, no login needed).

## Importing data

Managers and administrators import files in the **Imports** menu:

1. Generate sample files (see Commands), or use a real export.
2. Choose the file type (Production or Défauts) and the `.xlsx` file.
3. The file is fully checked first. If any row has an error, **nothing is saved** and the
   page lists every error with its Excel row and column. Otherwise the rows are saved.
4. Importing a file again replaces the data of the same days instead of doubling it.

The validation rules are listed in [docs/data-schema.md](docs/data-schema.md).

## Indicators

The home page shows the indicators of the last 7 days that have data, and the lines below
target. Formulas, breakdowns and targets are described in [docs/kpi.md](docs/kpi.md).

## Anomalies

The platform flags the unusual days of each line: a downtime, an output drop or a defect rate
far from what that line usually does (compared with its previous 20 working days). Each anomaly
shows the day's value, the usual value, the shift concerned, the main defect type and station when
relevant, and a suggested action. They appear on the home page, the dashboard, in the reports and
in the emails. Method and settings: [docs/anomalies.md](docs/anomalies.md).

## Forecasts

The platform extends each line's trend of the last 15 working days over the next 5: when the
achievement is falling or the defect rate rising significantly, it shows the expected level, the
day the target would be crossed, the likely cause (rising downtime, the defect type and station
that increase) and a preventive action. They appear on the home page, the dashboard (with a small
chart per line), in the reports that end on the last day of data and in the emails. Method,
settings and measured false alerts: [docs/forecasts.md](docs/forecasts.md).

## Dashboard

`/dashboard` (menu **Tableau de bord**, all users) shows the indicators of a chosen period
(default: the last 30 days of data) for all lines or for one line, with Chart.js charts:
production vs objective (line), achievement by shift and by line, quality rate by line, defect rate
over time and the Pareto of defect types. Values below target are shown in red, with the target as a
grey dashed line. Above the charts, **Points d'attention** lists the forecasts (when the period ends
on the last day of data) next to the anomalies of the period, each with its cause and action. Users only
see the production and quality parts they are allowed. Periods up to 31 days are shown by
day, up to 120 days by week, longer ones by month.

## Reports

Managers and administrators generate reports at `/reports/new`: choose the type, the period and
the format, and the file downloads. Each user only sees the report types they are allowed (set by
an administrator).

Every generated report is kept in the history at `/reports` (menu **Rapports**, all users):
search by type, format and covered period, and download again. Employees see the reports of the
types they are allowed; administrators can delete reports. The files are stored in
`app.reports.storage-dir` (`./data/reports/yyyy/MM/`), their description in the database: back up
both together.

| Type | Content |
|---|---|
| Rapport de production | production, objective, achievement, gap, availability; by line (chart), by period (chart), by shift, by project |
| Rapport qualité | quality rate, defects, PPM; defect Pareto (chart), quality by line and by period (charts with the target), by shift |

- **PDF**: JasperReports templates in `src/main/resources/reports/` (`report.jrxml` main layout,
  `tiles.jrxml` indicators, `table.jrxml` generic table), charts drawn with JFreeChart.
- **Excel**: a *Synthèse* sheet and one sheet per table, with real numbers and number formats.

Both formats are built from the same `ReportContent`, so they always show the same figures.

## Automatic sendings

Administrators set up automatic sendings in **Administration › Envois planifiés**: report
type, format, frequency and time, recipients.

| Frequency | Sent | Covers |
|---|---|---|
| Quotidien | every day at the chosen time (08:00 by default) | the day before |
| Hebdomadaire | on the chosen weekday | the previous week, Monday to Sunday |
| Mensuel | on the chosen day (1–28) | the previous month |

Each sending generates the report, adds it to the history (tagged *Planifié*) and emails it as an
attachment, with the headline indicators in the email body. A period without data (a Sunday,
files not imported yet) sends nothing and the status says so; a failed email keeps the report in
the history and shows the error. **Envoyer maintenant** sends at once, for testing.

How it works: Spring Mail (`JavaMailSender`, SMTP) for the emails; a `@Scheduled` task checks every
minute for due sendings, and the next sending time is computed from a cron expression and stored, so
a sending missed while the application was stopped is done once at the next start. Times are the
server's: check the time zone shown on the page (set `TZ` or `-Duser.timezone` if needed).

In development the emails go to Mailpit (`docker compose up -d mailpit`, then http://localhost:8025).

## ERP connection

The platform can read production data directly from the company ERP (DB2 for IBM i, jt400 driver),
**read-only**. Nobody outside the company needs to see the ERP: the company's IT team creates two
SQL views in the expected format and a read-only account, sets `ERP_URL`, `ERP_USER`,
`ERP_PASSWORD`, checks it with **Administration › Connexion ERP › Tester la connexion**, then sets
`APP_DATASOURCE_MODE=erp`. Defect details come from the ERP if a defect view is given, otherwise
from the imported Excel files. Step by step guide (in French, for the IT team):
[docs/erp-integration.md](docs/erp-integration.md), SQL template: [docs/erp/create-views.sql](docs/erp/create-views.sql).

## Configuration

| Setting | Meaning |
|---|---|
| `app.datasource.mode` | `excel` (imported files, default), `mock` (simulated data, no import needed), `erp` (company ERP) |
| `app.erp.*` | ERP connection, queries, shift codes (see the integration guide) |
| `app.datasource.mock.seed` | Seed of the simulated data |
| `app.import.*` | Field → Excel column name mapping |
| `app.kpi.achievement-target`, `app.kpi.quality-target` | Targets used to flag lines (0.95, 0.985) |
| `app.reports.storage-dir` | Folder of the generated report files (`./data/reports`) |
| `app.schedules.enabled` | `false` keeps the schedules but sends nothing (e.g. a test copy of the data) |
| `app.mail.from`, `app.mail.base-url` | Sender of the emails; address of the platform for the link in the emails |
| `app.anomaly.*` | Anomaly detection: window (20 days), scores (3.5 / 6), see [docs/anomalies.md](docs/anomalies.md) |
| `app.forecast.*` | Forecasts: window (15 days), horizon (5 days), see [docs/forecasts.md](docs/forecasts.md) |

In production these settings come from the environment variables listed in **Deployment**
(see `application-prod.yml`).

## Tests

`./mvnw test` runs 141 automated tests (JUnit 5, Spring Test, MockMvc):

- **Units**: KPI formulas and granularity, one test per import validation rule, ERP value conversion,
  schedule periods and cron, anomaly and forecast methods (including runs on the simulated plant that
  check the injected incidents and drifts are found).
- **Integration**: import with the database, PDF and Excel content, scheduled sending with a test mail
  server, report history and permissions.
- **Web**: pages, login, access rules (an employee cannot reach the administration, a production-only
  user never sees quality figures).

## Structure

```
src/main/java/com/automation/reporting/
├── anomaly/     AnomalyDetector (method), AnomalyService, Anomaly, Metric, AnomalyProperties
├── forecast/    Forecaster (trend method), ForecastService, Trend, ForecastProperties
├── config/      SecurityConfig (login, access rules), SchedulingConfig (scheduled tasks, clock)
├── data/        ProductionRecord, DefectRecord, Shift,
│                ProductionDataSource (interface) + ExcelDataSource, MockDataSource,
│                ProductionEntry / DefectEntry (imported rows) + repositories
├── erp/         ErpGateway (read-only JDBC, SELECT only), ErpDataSource (mode erp), ErpValues
│                (IBM i dates, CHAR padding, shift codes), ErpDiagnostics (connection test), ErpProperties
├── generator/   SyntheticDataFactory (simulation), SampleExcelWriter,
│                SampleFileGenerator (valid + invalid files), GeneratorCli
├── history/     StoredReport (report history), ReportHistoryService (generate + store, search,
│                permissions), ReportStorageProperties
├── importer/    ImportMappingProperties (column mapping), ExcelTable (reading + cell checks),
│                ProductionFileParser, DefectFileParser (validation rules),
│                ImportService, ImportBatch (import history)
├── kpi/         KpiCalculator (formulas), Figures, KpiReport, Granularity,
│                KpiThresholds (targets), KpiService
├── schedule/    ReportSchedule, Frequency (cron + covered period), ScheduleService (save, run due
│                sendings), SchedulePoller (every minute), ReportMailer (email + attachment)
├── report/      ReportType, ReportFormat, ReportContent (format-independent content),
│                ReportContentBuilder (what each report contains), ChartRenderer,
│                PdfReportRenderer (JasperReports), ExcelReportRenderer (POI), ReportService
├── user/        AppUser, Role, UserService, DatabaseUserDetailsService,
│                InitialUsersLoader (first admin + demo users)
└── web/         HomeController, DashboardController + DashboardCharts + ForecastCharts (chart data), LoginController,
                 AccountController, ImportController, ReportController, Formats (number formatting),
                 NavigationAdvice (active menu), admin/UserAdminController, admin/ScheduleAdminController,
                 admin/ErpAdminController

src/main/resources/
├── db/migration/       Flyway migrations (database schema)
├── reports/            JasperReports templates
├── templates/          Thymeleaf pages
├── static/css/         app.css (look of every page, on top of Bootstrap)
└── static/js/          dashboard.js (charts)
```

## Roadmap

- [x] Phase 0: project setup, data schema, simulated data, column mapping
- [x] Phase 1: users, roles and permissions in the database
- [x] Phase 2: Excel import and validation (`ExcelDataSource`)
- [x] Phase 3: KPI calculation (`KpiService`)
- [x] Phase 4: PDF and Excel reports (JasperReports, POI)
- [x] Phase 5: dashboard (Chart.js)
- [x] Phase 6: report history
- [x] Phase 7: scheduling and email
- [x] Phase 8: ERP connector (`ErpDataSource`, read-only) and integration guide
- [x] Phase 9: packaging (Docker, Flyway, offline assets) and documentation
- [x] Phase 10: anomaly detection with suggested actions (`AnomalyService`)
- [x] Phase 11: forecasts of the next days with preventive actions (`ForecastService`)
- [x] Readability: lighter layout of the dashboard and home page (*Points d'attention*)

Possible next steps:

- connect the real Excel export format or the ERP once the company provides access;
- HTTPS behind a reverse proxy, single sign-on with the company directory;
- let the team confirm or reject alerts, to tune the anomaly and forecast thresholds on real data.
