# IT3 Admin Management Black-Box Test Design

Issue: **#161** · Services under test: **#149** (`UserAccountService`, `ModalityCatalogService`,
`ExamTypeCatalogService`).

Use cases covered: **CU27 user accounts**, **CU28 modality catalog and maintenance windows**, **CU29 examination
type catalog**.

Test class: `server/src/test/java/es/uclm/esi/iso2/server/admin/blackbox/AdminManagementBlackBoxTest.java`
(JUnit Jupiter). Every test's `@DisplayName` starts with the partition id it covers, so a JaCoCo or Surefire report
can be traced back to this table.

## Test fixture

Fixed clock: **2026-12-07 10:00** (`NOW`). The fixture creates fresh in-memory repositories and services for each
test. Service calls are made through public methods; repositories seed scheduled/cancelled appointments and the
CU29 modality catalog.

For CU29, seed an active **MRI** modality and an inactive **CT** modality before each test.

## Test variables

| Variable | Kind | Domain |
|---|---|---|
| `username` | input | non-blank · `null` / `""` / blank · existing username in another case |
| `email` | input | valid address · shortest valid `"a@b"` · invalid `"ab"` · `null` / `""` / blank |
| `role` | input | `PATIENT`, `PHYSICIAN`, `ADMINISTRATIVE_STAFF`, `SYSTEM_ADMINISTRATOR` · `null` |
| `userId` | input | active user · deactivated user · unknown id |
| `modalityCode` | input | `"MRI"` · lowercase `"mri"` · unknown code |
| operating hours | input | null start/end · equal · start before end · start after end |
| maintenance window | input | valid interval · zero/negative duration |
| appointment | state | room matches/differs · inside/outside interval · `SCHEDULED`, `CANCELLED`, `CONFIRMED` |
| `examCode` | input | valid code · lowercase with hyphen · blank |
| `estimatedMinutes` | input | `1` · `0` (DTO rejects with `IllegalArgumentException`) |
| safety questions | input/output | `null` / empty / blank-only · one or two values · surrounding spaces |

## CU27 · User accounts — `UserAccountService`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU27-01 | Create a user for every role | `PATIENT`, `PHYSICIAN`, `ADMINISTRATIVE_STAFF`, `SYSTEM_ADMINISTRATOR` | Active account with the selected role |
| EP-CU27-02 | Missing username | `null`, `""`, `"   "` | `MISSING_DATA` |
| EP-CU27-03 | Missing email | `null`, `""`, `"   "` | `MISSING_DATA` |
| EP-CU27-04 | Missing role | `null` | `MISSING_DATA` |
| EP-CU27-05 | Email without `@` | `"ana.uclm.es"` | `INVALID_EMAIL` |
| EP-CU27-06 | Username already exists in another case | `"ANA"` after `"ana"` | `DUPLICATED_USERNAME` |
| EP-CU27-07 | Change operation on unknown id | `assignRole`, `lockUser`, `unlockUser`, `resetCredentials`, `deactivateUser`, `updateUser` | `UNKNOWN_USER` |
| EP-CU27-08 | Change operation on deactivated user | Same six operations | `INACTIVE_USER` |
| EP-CU27-09 | Deactivated account | `listUsers()` | Still listed with `isActive=false` (D-015) |
| EP-CU27-10 | Reset credentials on locked account | Locked account | Non-blank password returned and account unlocked |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU27-01 | Number and order of listed users | 0, 1 and 2 accounts | Sizes 0, 1 and 2 in creation order |
| BVA-CU27-02 | Shortest email containing `@` | `"a@b"`, `"ab"` | Accepted, `INVALID_EMAIL` |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-CU27-01 | Username has surrounding spaces | `" ana "` | Stored as `"ana"` |
| EG-CU27-02 | Reset twice consecutively | Two calls to `resetCredentials` | Different passwords |
| EG-CU27-03 | Rejected email update | `"bad"` | `INVALID_EMAIL`; old email unchanged |

## CU28 · Modality catalog and maintenance windows — `ModalityCatalogService`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU28-01 | Valid modality | MRI, 08:00–20:00, 30 minutes | Saved and found |
| EP-CU28-02 | Existing modality code | Save same code again | Updated, not duplicated |
| EP-CU28-03 | Missing modality fields | Blank code, name, or room | `MISSING_DATA` |
| EP-CU28-04 | Missing operating hour | Null start or end | `INVALID_MODALITY_DATA` |
| EP-CU28-05 | Deactivate modality | Existing modality | Still listed with `active=false` |
| EP-CU28-06 | Unknown modality code | Unknown code | `UNKNOWN_MODALITY` |
| EP-CU28-07 | Maintenance window without appointments | Valid room and interval | Saved with id `MNT-0001` |
| EP-CU28-08 | Scheduled appointment in the same room and interval | `SCHEDULED` | `MAINTENANCE_CONFLICT` |
| EP-CU28-09 | Scheduled appointment in another room | `SCHEDULED` | Maintenance window saved |
| EP-CU28-10 | Cancelled appointment in the same room and interval | `CANCELLED` | Maintenance window saved |
| EP-CU28-11 | Missing maintenance fields | Blank room/reason/admin id or null times | `MISSING_DATA` |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU28-01 | Operating-hours ordering | Start = end; start = end − 1 minute; start after end | `INVALID_MODALITY_DATA`; accepted; `INVALID_MODALITY_DATA` |
| BVA-CU28-02 | Appointment at window edges | Window 10:00–12:00; appointments at 09:59, 10:00, 11:59, 12:00 | Saved; conflict; conflict; saved |
| BVA-CU28-03 | Zero-duration maintenance window | Start = end | `INVALID_MODALITY_DATA` |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-CU28-01 | Modality code is lowercase | `"mri"` | Stored and found as `"MRI"` |
| EG-CU28-02 | Confirmed appointment in the maintenance interval | `CONFIRMED` | Window is saved. The CU28 analysis only checks `SCHEDULED` appointments. |

## CU29 · Examination type catalog — `ExamTypeCatalogService`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU29-01 | Valid examination type | Active MRI and one safety question | Saved, active, question listed |
| EP-CU29-02 | Missing exam fields | Blank exam code, name, or modality code | `MISSING_DATA` |
| EP-CU29-03 | Unknown modality | `"PET"` | `UNKNOWN_MODALITY` |
| EP-CU29-04 | Inactive modality | `"CT"` | `UNKNOWN_MODALITY` |
| EP-CU29-05 | Contrast without prerequisites | `null`, empty, or blank-only prerequisites | `INVALID_EXAM_DATA` |
| EP-CU29-06 | Contrast with prerequisite | One non-blank prerequisite | Saved |
| EP-CU29-07 | No contrast and no prerequisites | `requiresContrast=false` | Saved |
| EP-CU29-08 | Missing safety questions | `null`, empty, or blank-only questions | `MISSING_SAFETY_QUESTIONS` |
| EP-CU29-09 | Replace safety questions | Save same exam with new questions | Only new questions active; old questions inactive (D-015) |
| EP-CU29-10 | Deactivate and find exam | Existing and unknown code | Still listed, `active=false`; unknown gives `INVALID_EXAM_DATA` |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU29-01 | Estimated duration | `1`, `0` | Accepted; `IllegalArgumentException` from `ExaminationTypeDto` |
| BVA-CU29-02 | Number of safety questions | 0, 1 and 2 questions | `MISSING_SAFETY_QUESTIONS`; one listed; both listed in order |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-CU29-01 | Exam code is lowercase | `"mri-knee"` | Stored as `"MRI-KNEE"` |
| EG-CU29-02 | Safety question has surrounding spaces | `" Pacemaker? "` | Stored trimmed as `"Pacemaker?"` |

## Traceability summary

| Use case | EP | BVA | EG | Test group |
|---|---:|---:|---:|---|
| CU27 | 10 | 2 | 3 | `Cu27UserAccounts` |
| CU28 | 11 | 3 | 2 | `Cu28ModalitiesAndMaintenance` |
| CU29 | 10 | 2 | 2 | `Cu29ExaminationTypes` |
