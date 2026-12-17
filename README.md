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

Demo users (temporary, replaced by database users in phase 1):

| User | Password | Role |
|---|---|---|
| admin | admin | ADMIN |
| manager | manager | MANAGER |
| employe | employe | EMPLOYE |

Local tools in dev: H2 console at `/h2-console` (JDBC URL `jdbc:h2:file:./data/reporting`, user `sa`),
Mailpit at http://localhost:8025 when Docker Compose is running.

## Configuration

| Setting | Meaning |
|---|---|
| `app.datasource.mode` | `mock` (simulated data), `excel` (phase 2), `erp` (phase 8) |
| `app.datasource.mock.seed` | Seed of the simulated data |
| `app.import.*` | Field → Excel column name mapping |

Production: `SPRING_PROFILES_ACTIVE=prod`, with `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SMTP_HOST`,
`SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD` as environment variables (see `application-prod.yml`).
The prod profile has no demo users, so it is not usable before phase 1.

## Structure

```
src/main/java/com/automation/reporting/
├── config/      SecurityConfig (login, temporary demo users)
├── data/        ProductionRecord, DefectRecord, Shift,
│                ProductionDataSource (interface) + MockDataSource
├── generator/   SyntheticDataFactory (simulation), SampleExcelWriter,
│                SampleFileGenerator (valid + invalid files), GeneratorCli
├── importer/    ImportMappingProperties (column mapping)
└── web/         HomeController
```

## Roadmap

- [x] Phase 0: project setup, data schema, simulated data, column mapping
- [ ] Phase 1: users, roles and permissions in the database
- [ ] Phase 2: Excel import and validation (`ExcelDataSource`)
- [ ] Phase 3: KPI calculation (`KpiService`)
- [ ] Phase 4: PDF and Excel reports (JasperReports, POI)
- [ ] Phase 5: dashboard (Chart.js)
- [ ] Phase 6: report history
- [ ] Phase 7: scheduling and email
- [ ] Phase 8: ERP connector (`Db2DataSource`, read-only) and integration guide
- [ ] Phase 9: packaging and documentation
