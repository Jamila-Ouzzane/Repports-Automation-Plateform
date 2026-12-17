# Plateforme d'automatisation de génération de rapports industriels

Spring Boot web application that imports production data (Excel, later the company ERP),
calculates KPIs, generates PDF/Excel reports, shows a dashboard and emails reports on a schedule.

> The company's data is confidential: the project runs on **simulated data**.
> See [docs/data-schema.md](docs/data-schema.md) for the format and how to switch to the real one.

## Requirements

- Java 21
- Nothing else: `mvnw` downloads Maven automatically.
- Optional: Docker, to run PostgreSQL and Mailpit (`docker compose up -d`).

## Commands

Use `./mvnw` in Git Bash, `.\mvnw.cmd` in PowerShell.

```bash
# Run the tests
./mvnw test

# Start the app on http://localhost:8080
./mvnw spring-boot:run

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

Administrators manage accounts at `/admin/users`; every user can change their password
by clicking their name in the top bar. Accounts are disabled, never deleted, so the report
history keeps track of who generated what.

In prod, only the first administrator is created: set `APP_ADMIN_PASSWORD`, or leave it
empty and read the generated password in the logs at first start.

Local tools in dev: H2 console at `/h2-console` (JDBC URL `jdbc:h2:file:./data/reporting`, user `sa`),
Mailpit at http://localhost:8025 when Docker Compose is running.

## Importing data

Managers and administrators import files at `/imports` (menu **Imports**):

1. Generate sample files (see Commands), or use a real export.
2. Choose the file type (Production or Défauts) and the `.xlsx` file.
3. The file is fully checked first. If any row has an error, **nothing is saved** and the
   page lists every error with its Excel row and column. Otherwise the rows are saved.
4. Importing a file again replaces the data of the same days instead of doubling it.

The validation rules are listed in [docs/data-schema.md](docs/data-schema.md).

## Indicators

The home page shows the indicators of the last 7 days that have data, and the lines below
target. Formulas, breakdowns and targets are described in [docs/kpi.md](docs/kpi.md).

## Dashboard

`/dashboard` (menu **Tableau de bord**, all users) shows the indicators of a chosen period
(default: the last 30 days of data) for all lines or for one line, with Chart.js charts:
production vs objective, achievement by shift and by line, quality rate by line, defect rate
over time and the Pareto of defect types. Values below target are shown in red. Users only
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

Administrators set up automatic sendings at `/admin/schedules` (menu **Envois planifiés**): report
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

In development the emails go to Mailpit (`docker compose up -d`, then http://localhost:8025).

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

Production: `SPRING_PROFILES_ACTIVE=prod`, with `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SMTP_HOST`,
`SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `APP_ADMIN_PASSWORD`, `APP_REPORTS_DIR`, `APP_MAIL_FROM`, `APP_BASE_URL`, `APP_DATASOURCE_MODE`,
`ERP_URL`, `ERP_USER`, `ERP_PASSWORD` as environment variables (see `application-prod.yml`).

## Structure

```
src/main/java/com/automation/reporting/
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
└── web/         HomeController, DashboardController + DashboardCharts (chart data), LoginController,
                 AccountController, ImportController, ReportController, Formats (number formatting),
                 admin/UserAdminController, admin/ScheduleAdminController, admin/ErpAdminController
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
- [ ] Phase 9: packaging and documentation
