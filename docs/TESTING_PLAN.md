# Software Testing Plan — SESCAM Radiodiagnostics System (`2026-ISO2-A.05`)

> **Course:** Software Engineering II (ISO2) — UCLM (Topic **T4: Software Testing**, Labs **S.04.01 / S.04.02**, **Delivery 2 Cross-Testing**)  
> **Repository:** [`hatimbenayad/2026-ISO2-A.05`](https://github.com/hatimbenayad/2026-ISO2-A.05)  
> **Governing References:** `AGENTS.md`, `DECISIONS.md` (`D-011`, `D-015`, `D-017`, `D-018`, `D-022`, `D-029`, `D-030`)

---

## 1. Objectives & Scope

This Testing Plan formalizes Group `A.05`'s multi-layer verification strategy across all four Maven reactor modules (`common-contracts`, `server`, `client`, `app`), combining:
1. **Black-Box Functional Testing (`EP` / `BVA`):** Systematic Equivalence Partitioning and Boundary Value Analysis against use-case contracts `CU01–CU32`.
2. **White-Box Structural & Branch Coverage (`JaCoCo 0.8.14`):** Enforced **`>= 80%` line** and **`>= 75%` branch** coverage minimums per bundle in Maven `verify`.
3. **Architectural & Static Quality Checks (`ArchUnit`, `Checkstyle`, `SpotBugs`):** Automated compile/bytecode invariants verifying `D-017` decoupling and clean code metrics.
4. **Mutation Testing (`PITest`):** Optional fault-detection audit (`-Pmutation`) verifying test assertion strength.
5. **Cross-Module Integration & Delivery 2 Peer Cross-Testing (`P1–P3`):** End-to-end client-to-server workflows plus independent pair verification across three standalone repositories (`D-022`).

---

## 2. Test Levels & Frameworks

| Test Level | Framework / Tooling | Target Scope & Purpose |
| :--- | :--- | :--- |
| **Domain & Contract Unit Tests** | `JUnit 6.1.3` (`junit-jupiter`) | Validate `common-contracts` DTO invariants, immutable collections, `Role.includes(...)` hierarchy, and domain state machines (`ExaminationOrder`, `DiagnosticReport`, `Patient`, `AuthSession`). |
| **Service Black-Box Suites (`EP` / `BVA`)** | `JUnit 6.1.3` (`server/src/test/.../blackbox/`) | Verify valid/invalid partitions, boundary dates/amounts, exception contracts, and `D-015` / `D-018` business invariants using fixed `Clock` and in-memory persistence. |
| **Client MVC & Swing UI Tests** | `JUnit 6.1.3` + `GraphicsEnvironment.isHeadless()` guards | Verify controller role enforcement (`ClientOrderController`, `ClientAdmissionsController`, `ClientBillingController`, `ClientAuditController`, `ClientAppointmentController`, `ClientNotificationController`) and Swing workspace panels (`client/src/test/`). |
| **Architecture Fitness Tests** | `ArchUnit 1.5.1` (`ArchitectureFitnessTest`, `ClientArchitectureTest`) | Enforce `server` free of `javax.swing`/`java.awt` and `client` free of `server` imports (`D-017`). |
| **End-to-End Reactor Integration** | `JUnit 6.1.3` (`EndToEndWorkflowTest`, `RadiodiagnosticsDesktopAppTest` in `app/`) | Execute full multi-role lifecycles (`CU19 -> CU10 -> CU20–CU23 -> CU16 -> CU14 -> CU05–CU08 -> CU24–CU26 -> CU27–CU32`) against live controllers and live `server` services. |

---

## 3. Traceability Matrix — Black-Box Test Design Documents (`docs/testing/`)

Every `It2` and `It3` black-box suite maps each `@DisplayName` test directly to documented equivalence partitions and boundaries:

| Use Case Scope | Design Specification | Automated JUnit 6 Suite | Issue |
| :--- | :--- | :--- | :---: |
| **`CU14`, `CU15`, `CU17`** (PACS, reporting, clinical incidents) | [`it2-pacs-reporting-test-design.md`](testing/it2-pacs-reporting-test-design.md) | `DiagnosticReportServiceTest` / `PacsIntegrationServiceTest` | `#75` |
| **`CU01–CU04`** (Patient appointment self-service & own-care RBAC) | [`it3-patient-appointment-test-design.md`](testing/it3-patient-appointment-test-design.md) | `PatientAppointmentBlackBoxTest` | `#157` |
| **`CU05–CU09`** (Alerts, history, PDF export, surveys, prep guidelines) | [`it3-notifications-history-test-design.md`](testing/it3-notifications-history-test-design.md) | `NotificationsAndPdfBlackBoxTest` (`NotificationHistoryServiceTest`) | `#159` |
| **`CU20–CU23`** (Booking, rescheduling, soft-cancel, worklists) | [`it3-admissions-worklist-test-design.md`](testing/it3-admissions-worklist-test-design.md) | `AdmissionsBlackBoxTest` | `#153` |
| **`CU24–CU26`** (Tariffs, insurance auth, invoicing, admission incidents) | [`it3-billing-tariffs-test-design.md`](testing/it3-billing-tariffs-test-design.md) | `BillingBlackBoxTest` | `#155` |
| **`CU27–CU29`** (Users, modalities, maintenance windows, exam types) | [`it3-admin-management-test-design.md`](testing/it3-admin-management-test-design.md) | `AdminManagementBlackBoxTest` | `#161` |
| **`CU30–CU32`** (Backups, adapter endpoints, audit log & throughput) | [`it3-audit-metrics-test-design.md`](testing/it3-audit-metrics-test-design.md) | `AuditMetricsBlackBoxTest` | `#163` |

---

## 4. Quality Gates, Coverage & Execution Commands

### Standard Reactor Verification (CI Default)
- **Windows (PowerShell):** `.\mvnw.cmd -B verify`
- **Linux / macOS:** `./mvnw -B verify`
- **Headless explicit run:** `.\mvnw.cmd -B verify "-DargLine=@{argLine} -Djava.awt.headless=true"`

### Full Static Analysis + Coverage Gate (`-Pquality`)
```powershell
.\mvnw.cmd -B -Pquality clean verify
```
Enforces:
- **Surefire (`3.2.5`):** `0` failures, `0` errors, `0` skipped (`842` tests across `common-contracts`, `server`, `client`, `app`).
- **JaCoCo (`0.8.14`):** Minimum **`80%` line coverage** and **`75%` branch coverage** per bundle.
- **Checkstyle (`3.6.0` / `10.21.4`) & SpotBugs (`4.10.5.0`):** `0` violations and `0` bugs.

### Mutation Testing Profile (`-Pmutation`)
```powershell
.\mvnw.cmd -B -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage
```
Runs **PITest `1.30.2`** (`pitest-junit5-plugin 1.2.3`) to measure mutant kill ratio (`common-contracts` spot-check achieved `120/143` killed — `84%` mutation coverage, `94%` test strength).

### Unified Maven Site & Cross-Reference Portal (`Lab S.04.02`)
```powershell
.\mvnw.cmd -B clean install site site:stage
```
Stages unified HTML documentation into `target/staging/index.html`, including:
- Aggregated **Javadoc API docs** (`apidocs/index.html`, JDK 21) and per-module `apidocs/`
- Aggregated **JXR source & test cross-references** (`xref/index.html`, `xref-test/index.html`) linked from Checkstyle & Surefire reports
- **Surefire** (`surefire-report.html`), **SpotBugs** (`spotbugs.html`), and per-module **JaCoCo** (`jacoco/index.html`), **Checkstyle** (`checkstyle.html`), and **Taglist** (`taglist.html`) reports.

---

## 5. Delivery 2 Independent Cross-Testing (`D-022`)

Group `A.05` applies strict pair rotation (`develop` implementation vs. `hotfix` black-box/white-box theory PDFs and JUnit/JaCoCo `>= 80%` suites) across the three companion repositories:

| Problem | Repository | Step 1 (`develop` Code) | Step 2 (Theory PDF) | Step 3 (`hotfix` JUnit & JaCoCo) |
| :--- | :--- | :--- | :--- | :--- |
| **P1 — Parking Fee (`ET.02.02`)** | `ISO2-2026-GrupoA05-Testing-P1` | Hatim & Felipe | Mina & Ayca | Berke & Beyza |
| **P2 — Scholarships (`ET.02.03`)** | `ISO2-2026-GrupoA05-Testing-P2` | Mina & Ayca | Berke & Beyza | Hatim & Felipe |
| **P3 — Greenhouse (`ET.02.04`)** | `ISO2-2026-GrupoA05-Testing-P3` | Berke & Beyza | Hatim & Felipe | Mina & Ayca |
