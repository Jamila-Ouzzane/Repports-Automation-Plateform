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

## Configuration

| Setting | Meaning |
|---|---|
| `app.datasource.mode` | `excel` (imported files, default), `mock` (simulated data, no import needed), `erp` (phase 8) |
| `app.datasource.mock.seed` | Seed of the simulated data |
| `app.import.*` | Field → Excel column name mapping |
| `app.kpi.achievement-target`, `app.kpi.quality-target` | Targets used to flag lines (0.95, 0.985) |
| `app.reports.storage-dir` | Folder of the generated report files (`./data/reports`) |

Production: `SPRING_PROFILES_ACTIVE=prod`, with `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SMTP_HOST`,
`SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `APP_ADMIN_PASSWORD`, `APP_REPORTS_DIR` as environment variables (see `application-prod.yml`).

## Structure

```
src/main/java/com/automation/reporting/
├── config/      SecurityConfig (login, access rules)
├── data/        ProductionRecord, DefectRecord, Shift,
│                ProductionDataSource (interface) + ExcelDataSource, MockDataSource,
│                ProductionEntry / DefectEntry (imported rows) + repositories
├── generator/   SyntheticDataFactory (simulation), SampleExcelWriter,
│                SampleFileGenerator (valid + invalid files), GeneratorCli
├── history/     StoredReport (report history), ReportHistoryService (generate + store, search,
│                permissions), ReportStorageProperties
├── importer/    ImportMappingProperties (column mapping), ExcelTable (reading + cell checks),
│                ProductionFileParser, DefectFileParser (validation rules),
│                ImportService, ImportBatch (import history)
├── kpi/         KpiCalculator (formulas), Figures, KpiReport, Granularity,
│                KpiThresholds (targets), KpiService
├── report/      ReportType, ReportFormat, ReportContent (format-independent content),
│                ReportContentBuilder (what each report contains), ChartRenderer,
│                PdfReportRenderer (JasperReports), ExcelReportRenderer (POI), ReportService
├── user/        AppUser, Role, UserService, DatabaseUserDetailsService,
│                InitialUsersLoader (first admin + demo users)
└── web/         HomeController, DashboardController + DashboardCharts (chart data), LoginController,
                 AccountController, ImportController, ReportController, Formats (number formatting),
                 admin/UserAdminController
```

## Roadmap

- [x] Phase 0: project setup, data schema, simulated data, column mapping
- [x] Phase 1: users, roles and permissions in the database
- [x] Phase 2: Excel import and validation (`ExcelDataSource`)
- [x] Phase 3: KPI calculation (`KpiService`)
- [x] Phase 4: PDF and Excel reports (JasperReports, POI)
- [x] Phase 5: dashboard (Chart.js)
- [x] Phase 6: report history
- [ ] Phase 7: scheduling and email
- [ ] Phase 8: ERP connector (`Db2DataSource`, read-only) and integration guide
- [ ] Phase 9: packaging and documentation
