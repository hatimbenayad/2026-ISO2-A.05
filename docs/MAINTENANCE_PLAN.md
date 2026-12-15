# Software Maintenance Plan — SESCAM Radiodiagnostics System (`2026-ISO2-A.05`)

> **Course:** Software Engineering II (ISO2) — UCLM (Lab Session S.7 / Topic T5: Software Maintenance Management)  
> **Repository:** [`hatimbenayad/2026-ISO2-A.05`](https://github.com/hatimbenayad/2026-ISO2-A.05)  
> **Governing References:** ISO/IEC 25010 (Maintainability & Reliability), `DECISIONS.md` (`D-009`, `D-015`, `D-017`, `D-020`), `AGENTS.md`

---

## 1. Purpose & Scope

This plan defines the systematic maintenance process, automated quality gates, and historical defect-resolution log for all four submodules of the SESCAM Radiodiagnostics system (`common-contracts`, `server`, `client`, `app`) during Construction and Transition (`v0.3.0` -> `v1.0.0`).

---

## 2. Maintenance Taxonomy (ISO2 Topic T5)

Every post-baseline modification entering `develop` via Pull Request is classified under one of the four IEEE/ISO maintenance categories:

| Category | Trigger / Intent | Concrete Group A.05 Examples |
| :--- | :--- | :--- |
| **Corrective** | Defect where runtime or UI behavior violates requirements or breaks CI | **PR #205:** Fixed `MultiRoleNavigationContainer` dropping Billing navigation when integrating Admissions views.<br>**PR #209:** Fixed `ClientSwingViewTest` portability across desktop Windows vs. headless Linux CI.<br>**PR #214:** Redrew missing `CU17` (*Document incident*) analysis diagram after `#68/#69` mix-up. |
| **Adaptive** | Adjusting to OS, toolchain, JDK, or Git/documentation layout updates | **PR #43 / #53:** Cross-OS Maven Wrapper `3.9.16` and `.gitattributes` line-ending standardization.<br>**PR #210:** Cleaned nested `Physician/Physician/` path and `CU14` underscore naming.<br>**PR #222:** Standardized `sysadmin-use-cases.{png,vpp}` and updated 12-week Excel & `README.md`. |
| **Preventive** | Improving internal code quality, immutability, and defect resistance without altering external requirements | **Issue #225:** Raised JaCoCo gate (`80%` line / `75%` branch), added `Checkstyle`, `SpotBugs`, `ArchUnit` fitness tests, and `pitest-maven` mutation profile; replaced `new Random(...)` with `SplittableRandom` (`MockPacsAdapter`), fixed PDF `xref` `String.format` newline (`ReportPdfGenerator`, `ClientNotificationController`), hardened DTO `List.copyOf(...)` immutability, and marked non-extensible domain/service classes `final`. |
| **Perfective** | Enhancing documentation completeness, packaging usability, or non-functional maintainability | **Issue #226 / #227:** Executable desktop launcher, aggregated Javadoc + JXR site portal, and Transition Wiki alignment. |

---

## 3. Standard Change Control & Maintenance Workflow

Per Course Topic **T5 (Activities of a Change)** and Decision `D-009`:
1. **Change Request & Impact Analysis:** Open an issue in GitHub (`0` labels) identifying affected submodules (`common-contracts`, `server`, `client`, `app`), contracts, and tests.
2. **Root-Cause Identification:** Reproduce defects with deterministic unit/regression tests before modifying production code.
3. **Design & Architectural Guardrails:** Preserve `D-017` strict contract decoupling and `D-015` non-destructive deactivation (`CANCELLED` / `INACTIVE`).
4. **Implementation & Regression Verification:** Execute automated checks on a `bugfix/*` or `feature/*` branch:
   - Default verification & ArchUnit fitness checks: `.\mvnw.cmd -B verify` (Linux: `./mvnw -B verify`)
   - Full static analysis gate (`Checkstyle` + `SpotBugs`): `.\mvnw.cmd -B -Pquality verify`
   - Optional mutation testing audit (`PITest`): `.\mvnw.cmd -B -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage`
   - Multi-module HTML reporting (`Surefire`, `JaCoCo`, `Checkstyle`, `SpotBugs`): `.\mvnw.cmd -B clean install site site:stage`
5. **Peer Review & Traceability:** Merge via PR into `develop` (branch preserved per `D-020` / Kickoff Slide 9) and update Wiki `Test-Reports` / `DECISIONS.md` where applicable.

---

## 4. Automated Maintenance Tooling & Quality Gates

| Tool / Plugin | Scope & Ruleset | Enforcement Mode |
| :--- | :--- | :--- |
| **JaCoCo (`0.8.14`)** | Minimum **`80%` line coverage** (matching `AGENTS.md`) and **`75%` branch coverage** per bundle. | Mandatory in default `verify` |
| **ArchUnit (`1.5.1`)** | `ArchitectureFitnessTest` (`server`) & `ClientArchitectureTest` (`client`) verify `common-contracts` isolation, zero `javax.swing`/`java.awt` in `server`, and zero `server` imports in `client` (`D-017`). | Mandatory inside JUnit 6 suite |
| **Checkstyle (`10.21.4` / plugin `3.6.0`)** | `config/checkstyle/checkstyle.xml` enforces naming conventions, brace/import hygiene, `MethodLength <= 120`, and `CyclomaticComplexity <= 12`. | `-Pquality` gate + `site:stage` HTML report |
| **SpotBugs (`4.10.5.0`)** | Bytecode bug, nullability, format-string, randomness, mutable-representation, and constructor-finalizer checks (`config/spotbugs/spotbugs-exclude.xml` documents UI Swing/DI exclusions cleanly). | `-Pquality` gate + `site:stage` HTML report |
| **PITest (`1.30.2` + JUnit 5/6 plugin `1.2.3`)** | Bytecode mutation testing measuring test-suite fault detection strength beyond line coverage. | Opt-in `-Pmutation` profile |

---

## 5. Preventive Maintenance Execution Log (Issue #225 — `13/12/2026`)

Running the initial `-Pquality` baseline identified **35 SpotBugs bytecode findings** across `common-contracts` (`12`) and `server` (`23`) plus `VA_FORMAT_STRING_USES_NEWLINE` in `client`, all resolved cleanly:

| Module | Finding Type & Target | Root Cause & Corrective / Preventive Action | Post-Fix Status |
| :--- | :--- | :--- | :---: |
| `server` | `DMI_RANDOM_USED_ONLY_ONCE` (`MockPacsAdapter`) | Recreated `java.util.Random` inside `fetchSlices` — switched to deterministic `java.util.SplittableRandom`. | **0 findings** |
| `server` & `client` | `VA_FORMAT_STRING_USES_NEWLINE` (`ReportPdfGenerator`, `ClientNotificationController`) | Embedded `\n` in `String.format(...)` — moved `\n` outside `String.format` via `.append('\n')` to preserve strict 20-byte PDF `xref` records across OSes. | **0 findings** |
| `common-contracts` | `EI_EXPOSE_REP` / `EI_EXPOSE_REP2` (`AuthSessionDto`, `UserDto`, `MedicalRecordDto`, `MedicalRecord`) | Added defensive `List.copyOf(...)` in compact constructors and collection getters. | **0 findings** |
| `common-contracts` & `server` | `CT_CONSTRUCTOR_THROW` (`AuthSession` and 12 concrete domain/service classes) | Marked non-extensible concrete classes `public final class` to prevent partial-construction finalizer attacks. | **0 findings** |
| `client` | Swing widget getter / DI / Singleton `EI_EXPOSE_REP` (`ClientSessionContext`, panels, controllers) | Documented architectural exclusions in `config/spotbugs/spotbugs-exclude.xml` (UI getters intentionally expose components for Swing assembly/testing). | **0 findings** |
| `server` & `client` | Architecture boundary enforcement (`ArchUnit`) | Verified `ArchitectureFitnessTest` (`server`) and `ClientArchitectureTest` (`client`) pass alongside `Checkstyle` (`0` violations across all 4 modules). | **0 violations** |

- **Mutation Testing Spot-Check (`common-contracts` via `-Pmutation`):** `143` generated mutants, **`120` killed (`84%` mutation coverage, `94%` test strength)** in `24 s`.
- **Full Strict Verification (`.\mvnw.cmd -B -Pquality clean verify`):** `BUILD SUCCESS` with `0` Checkstyle violations and `0` SpotBugs defects across `common-contracts`, `server`, `client`, and `app`.
