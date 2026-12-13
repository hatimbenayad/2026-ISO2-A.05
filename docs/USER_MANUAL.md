# SESCAM Radiodiagnostics Desktop Client — User Manual

> **System:** SESCAM Radiodiagnostics & Medical Imaging Management System (`2026-ISO2-A.05`)  
> **Entry Point:** `es.uclm.esi.iso2.app.RadiodiagnosticsDesktopApp`  
> **Package Artifact:** `app/target/radiodiagnostics-<version>.jar` (executable shaded JAR)

---

## 1. Prerequisites & Building

- **Java Development Kit (JDK):** JDK 21 or newer on `PATH`.
- **Maven:** No local Maven installation is required; use the included Maven Wrapper (`./mvnw` on Linux/macOS or `.\mvnw.cmd` on Windows PowerShell).

### Build & Verify the Full Reactor

- **Windows (PowerShell):**
  ```powershell
  .\mvnw.cmd -B clean package
  ```
- **Linux / macOS (`bash` / `zsh`):**
  ```bash
  ./mvnw -B clean package
  ```

To execute the full quality gate (unit tests, end-to-end integration tests, ArchUnit module rules, JaCoCo >= 80% line / >= 75% branch thresholds, Checkstyle, and SpotBugs):

```powershell
.\mvnw.cmd -B -Pquality clean verify
```

---

## 2. Launching the Desktop Application

Once packaged, run the shaded executable JAR directly from the repository root:

```bash
java -jar app/target/radiodiagnostics-0.4.0-SNAPSHOT.jar
```

*(After final release tagging, replace `0.4.0-SNAPSHOT` with `1.0.0`.)*

### Headless / Smoke-Test Mode

In headless environments (such as CI runners or SSH terminals without X11/Wayland) or when `--no-gui` is passed, `RadiodiagnosticsDesktopApp` initializes the full in-memory service graph and sample clinical records and exits cleanly with status `0`:

```bash
java -Djava.awt.headless=true -jar app/target/radiodiagnostics-0.4.0-SNAPSHOT.jar --no-gui
```

---

## 3. Pre-Seeded SESCAM Demo Data

On startup, `RadiodiagnosticsDesktopApp.createApplicationBundle()` wires all `server` services (`PatientRegistryService`, `ExaminationOrderService`, `DiagnosticReportService`, `AppointmentService`, `AdmissionsService`, `BillingService`, `NotificationHistoryService`, and `ServerAdminFacade`) in memory (per `D-030`) and seeds ready-to-use records:

| Category | Sample Records Available Immediately |
| :--- | :--- |
| **Patients (`CU19`)** | `PAT-0001` (`CIP-DEMO-001` — Lucia Martinez, DNI `12345678A`) · `PAT-0002` (`CIP-DEMO-002` — Carlos Ruiz, DNI `87654321B`) |
| **Orders & Reports (`CU10–CU16`)** | `ORD-0001` (`PAT-0001`, `MRI`, `URGENT` -> `REPORTED` with signed `REPORT-1`) · `ORD-0002` (`PAT-0002`, `CT`, `ROUTINE` -> `ORDERED`) |
| **Rooms & Modalities (`CU20`, `CU28`)** | `MRI-ROOM-1` (`MRI`, 30-min slots `08:00–20:00`) · `CT-ROOM-1` (`CT`, 20-min slots `08:00–20:00`) |
| **Tariffs & Insurance (`CU24–CU25`)** | `MRI-01` (`240.00 EUR`, `1.5x` urgent) · `CT-01` (`180.00 EUR`, `1.5x` urgent) · `XRAY-01` (`65.00 EUR`, `1.25x` urgent) · Active policy `POL-SESCAM-100` (`80%` coverage) |
| **Notifications & Preparation (`CU05–CU09`)** | Unread alerts `NOTIF-001` and `NOTIF-002` for `CIP-DEMO-001`; preparation codes `MRI-BRAIN`, `CT-CONTRAST`, `US-ABDOMEN`, `XRAY-CHEST` |
| **Users & Adapters (`CU27–CU32`)** | Seeded accounts (`dr.demo`, `admissions.demo`, `admin.demo`), active mock adapters (`SSO`, `PACS`), and audit trail entries |

---

## 4. Navigation & Demo Role Switcher

The main window (`SESCAM Radiodiagnostics`, `960x640`) uses `MainWindowFrame` and `MultiRoleNavigationContainer` to enforce role-based access dynamically against `ClientSessionContext`.

### Switching Roles Without External SSO

Use the top menu bar **Session -> Demo Role** to switch personas live:

- **Switch to Patient (CU01-CU09):** Signs in as `CIP-DEMO-001` with `Role.PATIENT`.
- **Switch to Physician (CU10-CU18):** Signs in as `dr.demo` with `Role.PHYSICIAN` *(default startup session)*.
- **Switch to Admissions Staff (CU19-CU26):** Signs in as `admissions.demo` with `Role.ADMINISTRATIVE_STAFF`.
- **Switch to System Administrator (CU27-CU32):** Signs in as `admin.demo` with `Role.SYSTEM_ADMINISTRATOR`.
- **Session -> Clear session:** Signs out immediately and returns the workspace to unauthenticated Guest mode (disabling protected role navigation buttons).
- **File -> Exit / Help -> About:** Closes the desktop window or displays version/system information.

The bottom status bar displays the active user and granted role list after every transition.

---

## 5. Role-by-Role Workspace Guide

### 5.1 Patient (`Role.PATIENT`, `CU01–CU09`)

1. Open **Session -> Demo Role -> Switch to Patient (CU01-CU09)**.
2. Select **Clinical History & Alerts** (`ClinicalHistoryPanel`) to load unread notifications (`CIP-DEMO-001`), inspect finalized diagnostic reports (`PAT-0001`), consult preparation instructions (`MRI-BRAIN`, `CT-CONTRAST`), or submit a satisfaction survey score (`1–5`).
3. Select **PDF Export Viewer** (`PdfExportViewerPanel`) to preview a finalized diagnostic report and generate its `%PDF-1.4` document payload.

### 5.2 Physician (`Role.PHYSICIAN`, `CU10–CU18`)

1. Open **Session -> Demo Role -> Switch to Physician (CU10-CU18)** *(active by default on startup)*.
2. Open **Physician Workspace** (`PhysicianWorkspacePanel`) to prescribe new examination orders (`PAT-0001` / `PAT-0002`, modality `MRI`/`CT`/`XRAY`, priority `ROUTINE`/`URGENT`) and filter existing orders by status.
3. Cancel obsolete orders safely (`CANCELLED` status preserved per `D-015` — orders are never deleted).
4. Note (`D-018`): `Role.PHYSICIAN` includes read-only personal care agenda consultation (`consultAppointments`), while patient-only booking confirmations remain restricted to `Role.PATIENT` sessions.

### 5.3 Admissions Staff (`Role.ADMINISTRATIVE_STAFF`, `CU19–CU26`)

1. Open **Session -> Demo Role -> Switch to Admissions Staff (CU19-CU26)**.
2. Open **Admissions Workspace** (`AdmissionsWorkspacePanel`):
   - Admit or discharge patients with hospital bed assignment (`CU19`).
   - Book room calendar slots using `yyyy-MM-dd HH:mm` timestamps (`MRI-ROOM-1`, `CT-ROOM-1`, e.g., `2026-12-18 10:00` to `2026-12-18 10:30` for order `ORD-0002`) with automatic overlap conflict detection (`CU20`).
   - Generate priority-sorted radiographer shift worklists by technician ID and `yyyy-MM-dd` date (`CU23`).
3. Open **Billing & Incidents** (`BillingWorkspacePanel`):
   - Calculate routine or urgent tariffs (`MRI-01`, `CT-01`, `XRAY-01`) (`CU24`).
   - Verify health insurance coverage (`POL-SESCAM-100`) and issue invoices for `PERFORMED` or `REPORTED` orders (`ORD-0001`) (`CU25`).
   - Log admission delay or coordination incidents (`CU26`).

### 5.4 System Administrator (`Role.SYSTEM_ADMINISTRATOR`, `CU27–CU32`)

1. Open **Session -> Demo Role -> Switch to System Administrator (CU27-CU32)**.
2. Open **Audit Log & Adapters** (`AuditDashboardPanel`) to:
   - Query the append-only chronological security audit trail by date range and actor (`CU32`).
   - Update endpoint URLs, timeout seconds (`1–120`), retry attempts (`0–5`), and mock mode flags for external hospital adapters (`SSO`, `EHR`, `ADMISSIONS`, `PACS`) (`CU31`).
