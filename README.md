# SESCAM Radiodiagnostics & Medical Imaging Management System (`2026-ISO2-A.05`)

> **Course:** Software Engineering II (ISO2) — Escuela Superior de Informática (UCLM) · Academic Year 2026/2027  
> **Team:** Group `2026-ISO2-A.05` · **Current Baseline:** `1.0.0` (Release [`v1.0.0`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v1.0.0) — It4 Transition Final Submission)  
> **Documentation Portal:** [Project GitHub Wiki](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki)

---

## 1. Project Overview

This repository implements an end-to-end **Radiodiagnostics and Medical Imaging Management System** for the regional healthcare service (**SESCAM**), developed under the **Unified Process (UP)** across Inception (`It0`), Elaboration (`It1`), Construction I–II (`It2–It3`), and Transition (`It4`).

The system implements **32 Functional Requirements (`RF01–RF32`) / Use Cases (`CU01–CU32`)** across four human roles and four external hospital integrations:

| Category | Actors / Systems | Scope |
| :--- | :--- | :--- |
| **Human Actors (`A01–A04`)** | `PATIENT`, `PHYSICIAN`, `ADMINISTRATIVE_STAFF`, `SYSTEM_ADMINISTRATOR` | Self-service bookings, clinical orders & diagnostic reports, admissions worklists, tariff billing, user/modality administration, and security audits. Note: `PHYSICIAN.includes(PATIENT)` per `Role.java` (`D-007`, `D-018`) for own-care self-service. |
| **External Systems (`E01–E04`)** | SESCAM Identity Provider (`E01`), SESCAM EHR (`E02`), Notification Gateway (`E03`), RIS / PACS (`E04`) | Hermetic mock adapters (`NoOp*` / server adapters) verified without external network dependencies. |

---

## 2. Four-Module Maven Architecture

Following Architectural Decisions `D-017` and `D-030`, the codebase is structured as a multi-module Maven reactor (`es.uclm.esi.iso2:radiodiagnostics`, Java 21):

```text
2026-ISO2-A.05/
├── pom.xml                      # Parent POM (Maven 3.9.16 wrapper, Java 21, JUnit 6.1.3, Surefire 3.2.5, JaCoCo 0.8.14, Site 3.21.0)
├── common-contracts/            # Shared domain entities, immutable DTO records, Role/RBAC contracts, and service interfaces
├── server/                      # Thread-safe in-memory repositories (ConcurrentHashMap), business services (CU01–CU32), and mock E01–E04 adapters
├── client/                      # Java Swing desktop UI panels, controllers, ClientSessionContext, and navigation container (D-017 isolated)
├── app/                         # Executable desktop assembly (RadiodiagnosticsDesktopApp), shaded uber-JAR, and cross-module EndToEndWorkflowTest (D-030)
├── config/                      # Checkstyle ruleset & SpotBugs exclusions (-Pquality profile)
├── docs/
│   ├── USER_MANUAL.md           # Build, runnable JAR launch, Demo Role Switcher, and per-role desktop guide
│   ├── TESTING_PLAN.md          # Multi-layer JUnit 6, EP/BVA, JaCoCo, PITest, and Delivery 2 testing strategy
│   ├── MAINTENANCE_PLAN.md      # ISO/IEC 25010 maintenance workflow & static analysis defect-resolution log
│   ├── diagrams/                # UML use-case diagrams, CU01–CU32 BCE communication diagrams (.vpp/.png), It1–It3 design diagrams
│   ├── management/              # Weekly RADIT Time_Tracking_ISO2_A05.xlsx and AI_TOKEN_LOG.md telemetry ledger
│   └── testing/                 # Black-box Equivalence Partitioning (EP) & Boundary Value Analysis (BVA) test design matrices
├── AGENTS.md                    # Engineering & AI governance rules (D-014)
└── DECISIONS.md                 # Architectural & SCM Decision Log (D-001 through D-032)
```

### Submodule Breakdown

- **`common-contracts` (`es.uclm.esi.iso2:common-contracts`):** Immutable Java 21 DTOs, domain models (`Role`, `AuthSessionDto`, appointments, orders, diagnostic reports, invoices, incidents, system catalog, audit logs), and shared service contracts (`CU01–CU32`).
- **`server` (`es.uclm.esi.iso2:server`):** Stateful business services and thread-safe in-memory persistence covering:
  - **Patient Self-Service & Notifications (`CU01–CU09`):** Appointment booking/rescheduling/cancellation with own-care RBAC, clinical history retrieval, alert dispatch, and diagnostic report PDF generation.
  - **Physician Clinical Workflows (`CU10–CU18`):** Examination order prescription, updates/cancellations, radiologist schedules, procedure execution, pharmacovigilance/safety incident reporting (`CU17`), and DICOM/PACS report authoring.
  - **Admissions & Patient Registry (`CU19–CU23`):** Patient registration (`DNI/NIE` validation), resource calendar slot allocation, admissions worklists, and rescheduling/cancellations.
  - **Billing & Incidents (`CU24–CU26`):** Procedure tariff calculation, insurance invoicing, waiting lists/triage, and delay incident logging.
  - **System Administration & Audit (`CU27–CU32`):** User accounts, modality/exam catalogs, maintenance windows, immutable security audit log, backup/recovery service, and hermetic E01–E04 adapters.
- **`client` (`es.uclm.esi.iso2:client`):** Swing desktop client organized via MVC controllers (`ClientOrderController`, `ClientAdmissionsController`, `ClientBillingController`, `ClientNotificationController`, `ClientAdminController`, `ClientAuditController`) and view panels inside `MultiRoleNavigationContainer` / `MainWindowFrame`.
- **`app` (`es.uclm.esi.iso2:app`):** Thin composition-root module (`D-030`) housing `RadiodiagnosticsDesktopApp`, `ServerAdminFacade`, `EndToEndWorkflowTest`, and `maven-shade-plugin` packaging (`radiodiagnostics-<version>.jar`).

---

## 3. Build, Test & Quality Gate Instructions

Only **JDK 21** needs to be installed locally. The Maven Wrapper downloads and caches **Maven 3.9.16** in `~/.m2/wrapper/` automatically (`D-011`, `#43`).

### Compile & Run Full Verification

- **Linux / macOS (`bash` / `zsh`):**
  ```bash
  ./mvnw clean compile
  ./mvnw clean verify
  ```
- **Windows (PowerShell):**
  ```powershell
  .\mvnw.cmd clean compile
  .\mvnw.cmd clean verify
  ```
- **Force headless execution explicitly (optional):**
  ```bash
  ./mvnw clean verify -DargLine="-Djava.awt.headless=true"
  ```
  *(Swing UI tests in `client` also adapt portably to desktop displays via `GraphicsEnvironment.isHeadless()`.)*

### Generate Multi-Module Reports & Javadoc (`Lab S.04.02`)

```bash
./mvnw clean install site site:stage
```
Open `target/staging/index.html` in a browser (do not open `target/site/index.html` directly, as relative cross-module links, Javadocs `apidocs/`, and JXR `xref/` are resolved during `site:stage`).

### CI/CD & Quality Gates (Verified on `develop`)

Every push and pull request targeting `develop` or `main` runs `mvn -B verify` via `.github/workflows/maven.yml`, alongside the full static analysis gate `mvnw -B -Pquality clean verify` (`Checkstyle` + `SpotBugs` + `ArchUnit` + optional `-Pmutation` `PITest`):
- **JaCoCo Quality Gate:** minimum **>= 80% Line Coverage** and **>= 75% Branch Coverage** per module (`#225`).
- **Verified `v1.0.0` / `develop` Baseline:** **843 JUnit 6 tests** passing (`0` failures, `0` errors, `0` skipped):
  - `common-contracts`: **90 tests** · **88.74%** line (`410/462`) · **88.30%** branch (`83/94`)
  - `server`: **615 tests** · **98.83%** line (`1,856/1,878`) · **93.92%** branch (`742/790`)
  - `client`: **133 tests** · **94.42%** line (`1,641/1,738`) · **87.26%** branch (`363/416`)
  - `app`: **5 tests** · **92.57%** line (`137/148`) · **83.33%** branch (`15/18`)
  - **Combined Reactor Total:** **95.69%** line coverage (`4,044/4,226`) · **91.27%** branch coverage (`1,203/1,318`) · **0** Checkstyle violations · **0** SpotBugs bugs.

---

## 4. Desktop Client User Manual & Usage Notes

The desktop UI is hosted by `es.uclm.esi.iso2.client.presentation.MainWindowFrame` (`"SESCAM Radiodiagnostics"`, `960x640`), which wraps `MultiRoleNavigationContainer` and enforces role-based access dynamically against `ClientSessionContext.getInstance()`.

### How the Client Session & Navigation Work

1. **Session Context (`ClientSessionContext`):** Holds the active `AuthSessionDto` (username, granted `Role` set, bearer token, expiration timestamp). Use **`Session -> Demo Role`** in `MainWindowFrame` to switch roles live (`Patient`, `Physician`, `Admissions Staff`, `System Administrator`), or **`Session -> Clear session`** to sign out immediately and return to Guest mode.
2. **Offline Prototyping vs. Executable Desktop App:** Default constructors on `MainWindowFrame` and `MultiRoleNavigationContainer` wire in-memory no-op adapters (`NoOp*Service`), whereas `RadiodiagnosticsDesktopApp` (in `app/`, see [`docs/USER_MANUAL.md`](docs/USER_MANUAL.md)) wires live `server` services with pre-seeded SESCAM records (`java -jar app/target/radiodiagnostics-1.0.0.jar`).
3. **Role-Gated Workspace Cards (`MultiRoleNavigationContainer`):**

| Sidebar Card / Panel | Card Key / View Class | Required `Role` | Supported Workflows |
| :--- | :--- | :--- | :--- |
| **Clinical History & Alerts** | `CARD_HISTORY` (`ClinicalHistoryPanel`) | Any (including Guest / `PATIENT`) | View personal clinical history, alerts, and open diagnostic report exports directly in the PDF viewer (`CU05–CU09`). |
| **PDF Export Viewer** | `CARD_PDF` (`PdfExportViewerPanel`) | Any (including Guest / `PATIENT`) | Inspect generated diagnostic PDF payloads exported from clinical history records (`CU07`). |
| **Patient Self-Service View** | `PatientAppointmentView` | `PATIENT` (plus `PHYSICIAN` read-only own agenda `CU01` via `includes`; `CU02–CU04` strictly `PATIENT`) | Patient self-service appointment lookup (`CU01`) and `PATIENT`-only booking confirmation, rescheduling, and cancellation (`CU02–CU04`). |
| **Physician Workspace** | `CARD_PHYSICIAN` (`PhysicianWorkspacePanel`) | `PHYSICIAN` | Prescribe examination orders (`CU10`), modify/cancel pending orders (`CU11–CU12`), review radiologist worklists & reports (`CU13–CU18`). |
| **Admissions Workspace** | `CARD_ADMISSIONS` (`AdmissionsWorkspacePanel`) | `ADMINISTRATIVE_STAFF` | Manage patient registry (`CU19`), allocate radiology calendar slots, and coordinate staff worklists (`CU20–CU23`). |
| **Billing & Incidents** | `CARD_BILLING` (`BillingWorkspacePanel`) | `ADMINISTRATIVE_STAFF` | Compute procedure tariffs, generate insurance invoices, manage triage/waiting lists, and log delay incidents (`CU24–CU26`). |
| **Audit Log & Adapters** | `CARD_AUDIT` (`AuditDashboardPanel`) | `SYSTEM_ADMINISTRATOR` | Inspect immutable security audit events, trigger backup/recovery operations, and check `E01–E04` adapter status (`CU30–CU32`). |
| **SysAdmin Console** | `SystemAdminWorkspacePanel` | `SYSTEM_ADMINISTRATOR` | Administer user accounts/roles, radiology modality catalog, exam types, and maintenance windows (`CU27–CU29`). |

When `refreshForCurrentSession()` executes after login, navigation buttons enable strictly according to the user's `Role` (`physicianNavButton`, `billingNavButton`, `admissionsNavButton`, `auditNavButton`), while `historyNavButton` and `pdfNavButton` stay accessible across authenticated sessions (`CARD_PHYSICIAN`, `CARD_BILLING`, `CARD_ADMISSIONS`, `CARD_HISTORY`, `CARD_PDF`, `CARD_AUDIT`). `PatientAppointmentView` and `SystemAdminWorkspacePanel` are standalone role panels instantiated and verified in their controller/Swing test suites rather than registered as sidebar cards inside `MultiRoleNavigationContainer`.

---

## 5. Documentation, Wiki & Release History

### Project Wiki & Management Artifacts

- **Wiki Portal:** [Home](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki) · [Requirements & Use Cases](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki/Requirements-and-use-cases) · [Planification](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki/Planification) · [Minutes of Meetings](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki/Minutes-of-meetings) · [Test Reports](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki/Test-Reports) · [Team & Roles](https://github.com/hatimbenayad/2026-ISO2-A.05/wiki/Team-and-roles)
- **Repository Governance & Plans:** [`DECISIONS.md`](DECISIONS.md) (`D-001`–`D-032`) · [`AGENTS.md`](AGENTS.md) · [`USER_MANUAL.md`](docs/USER_MANUAL.md) · [`TESTING_PLAN.md`](docs/TESTING_PLAN.md) · [`MAINTENANCE_PLAN.md`](docs/MAINTENANCE_PLAN.md) · [`Time_Tracking_ISO2_A05.xlsx`](docs/management/Time_Tracking_ISO2_A05.xlsx) · [`AI_TOKEN_LOG.md`](docs/management/AI_TOKEN_LOG.md)
- **Design & Analysis Models:** [`docs/diagrams/use-cases/`](docs/diagrams/use-cases) · [`docs/diagrams/analysis/`](docs/diagrams/analysis) (`CU01–CU32` BCE diagrams) · [`docs/diagrams/design/`](docs/diagrams/design) (`It1`, `It2`, `It3` architecture diagrams)
- **Black-Box Test Design Specs:** [`docs/testing/`](docs/testing) (EP/BVA test tables for `It2` and `It3`)

### Semantic Versioning Releases (`main`)

| Version Tag | Phase / Iteration | Key Milestone Scope |
| :--- | :--- | :--- |
| [`v0.0.1`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v0.0.1) | **It0 — Inception** | Repository setup, Git Flow (`D-009`), Maven Wrapper, and actor/requirement scope (`RF01–RF32`). |
| [`v0.1.0`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v0.1.0) | **It1 — Elaboration** | 3-module Maven architecture, Patient Registry (`CU19`), 85 baseline tests, and `>= 75%` JaCoCo gate. |
| [`v0.2.0`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v0.2.0) | **It2 — Construction I** | Physician orders & PACS/reporting core (`CU10–CU18`), hermetic `E02/E04` mocks, and multi-module Maven Site reports. |
| [`v0.3.0`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v0.3.0) | **It3 — Construction II** | Complete `CU01–CU32` implementation across `common-contracts`, `server`, and `client`; 833 tests passing (`96.19%` line cov). |
| [`v1.0.0`](https://github.com/hatimbenayad/2026-ISO2-A.05/releases/tag/v1.0.0) | **It4 — Transition** | Final housekeeping, `app/` executable desktop JAR + pre-seeded SESCAM demo mode, quality plugins (`ArchUnit`, `Checkstyle`, `SpotBugs`, `PITest`), and final submission baseline. |

---

## 6. Testing Part (Delivery 2 — Cross-Testing Repositories)

Per the Independent Verification Rule (`D-022`), Group `A.05` rotates three pairs across three standalone Maven repositories (`develop` for Step 1 implementation, `hotfix` for Step 2 Theory PDFs & Step 3 black-box/white-box JUnit suites with `>= 80%` JaCoCo coverage):

| Problem | Repository | Step 1 (`develop` Code) | Step 2 (Theory PDF) | Step 3 (`hotfix` JUnit & JaCoCo) |
| :--- | :--- | :--- | :--- | :--- |
| **Problem 1 — Parking Fee Calculator (`ET.02.02`)** | [`ISO2-2026-GrupoA05-Testing-P1`](https://github.com/hatimbenayad/ISO2-2026-GrupoA05-Testing-P1) | Pair 1 (Hatim & Felipe) | Pair 2 (Mina & Ayça) | Pair 3 (Berke & Beyza) |
| **Problem 2 — University Scholarships (`ET.02.03`)** | [`ISO2-2026-GrupoA05-Testing-P2`](https://github.com/hatimbenayad/ISO2-2026-GrupoA05-Testing-P2) | Pair 2 (Mina & Ayça) | Pair 3 (Berke & Beyza) | Pair 1 (Hatim & Felipe) |
| **Problem 3 — Smart Greenhouse Irrigation (`ET.02.04`)** | [`ISO2-2026-GrupoA05-Testing-P3`](https://github.com/hatimbenayad/ISO2-2026-GrupoA05-Testing-P3) | Pair 3 (Berke & Beyza) | Pair 1 (Hatim & Felipe) | Pair 2 (Mina & Ayça) |

---

## 7. Team (`Group 2026-ISO2-A.05`)

| Member | GitHub | Primary Role & Focus |
| :--- | :--- | :--- |
| **Hatim Ben Ayad** | [`@hatimbenayad`](https://github.com/hatimbenayad) | Project Coordinator, QA Lead, Admissions (`CU19–CU23`), Wiki & Releases |
| **Felipe Dionisio** | [`@Felipe-Dionisio`](https://github.com/Felipe-Dionisio) | Secretary, Software Architect, Server Lead, Audit & Adapters (`CU30–CU32`) |
| **Mina Özdoğan** | [`@minaOZ`](https://github.com/minaOZ) | Maven Expert, SysAdmin (`CU27–CU29`), Physician Analysis & Mock Adapters |
| **Ayça Görgülü** | [`@aycagorgulu0`](https://github.com/aycagorgulu0) | Maven Expert, Billing & Tariffs (`CU24–CU26`), Diagnostic Reporting (`CU14–CU17`) |
| **Berke Taha Özdemir** | [`@berquepica`](https://github.com/berquepica) | Git Expert, Notifications & Clinical History (`CU05–CU09`), Desktop UI & Client Design |
| **Beyza Nur Balota** | [`@beyzabalota1`](https://github.com/beyzabalota1) | Git Expert, Constraints/RADIT Tracking, Patient Self-Service (`CU01–CU04`) & Orders (`CU10–CU12`, `CU16`) |
