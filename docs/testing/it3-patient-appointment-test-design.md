# IT3 Patient Appointment Self-Service Black-Box Test Design

Issue: **#157** · Service under test: **#147** (`AppointmentService`, through the `IAppointmentService` contract)

Use cases covered: **CU01 consult scheduled appointments**, **CU02 confirm appointment**, **CU03 request reschedule**,
**CU04 cancel appointment**.

Test class: `server/src/test/java/es/uclm/esi/iso2/server/appointments/blackbox/PatientAppointmentBlackBoxTest.java`
(JUnit 6 / Jupiter). Every test's `@DisplayName` starts with the partition id it covers, so a JaCoCo or Surefire
report can be traced back to this table.

## Test fixture

Fixed clock: **2026-12-01 10:00** (`NOW`). Patients, identified by their CIP (health card number):

| Patient | CIP | State |
|---|---|---|
| Own patient (the caller) | `CLM-0001` | Active |
| Another patient | `CLM-0002` | Active |
| Discharged patient | `CLM-0003` | Discharged on 2026-11-30 |

Appointments are seeded through the repository only; all actions and checks go through the public contract, so the
tests do not depend on the internal design of the service.

## Test variables

| Variable | Kind | Domain |
|---|---|---|
| `patientCip` | input | CIP of an active patient · unknown CIP · discharged patient's CIP · `null` / `""` / blank |
| `appointmentId` | input | own appointment · another patient's appointment · unknown id · `null` / blank |
| appointment `status` | state | `REQUESTED`, `SCHEDULED`, `CONFIRMED`, `RESCHEDULE_REQUESTED`, `CANCELLED`, `COMPLETED` |
| `requestedTime` (CU03) | input | after `NOW` · equal to `NOW` · before `NOW` |
| `justification` (CU03, CU04) | input | non-blank text · `null` / `""` / blank |
| result | output | `AppointmentDto` with the new status · exception type |

## CU01 · Consult scheduled appointments — `getPatientAppointments(cip)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU01-01 | Active patient with appointments | `CLM-0001` with 2 appointments | Own appointments only, earliest first |
| EP-CU01-02 | Other patients also have appointments | `CLM-0002` has 1 appointment | Never included in the caller's list (D-018) |
| EP-CU01-03 | Cancelled appointments | 1 `CANCELLED` appointment | Still listed with its status (D-015) |
| EP-CU01-04 | Missing CIP | `null`, `""`, `"   "` | `IllegalArgumentException` |
| EP-CU01-05 | Unknown CIP | `CLM-9999` | `NoSuchElementException` |
| EP-CU01-06 | Discharged patient | `CLM-0003` | `IllegalStateException` |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU01-01 | Size of the result | 0, 1 and 2 appointments | Empty list, one element, two elements in time order |
| BVA-CU01-02 | Two appointments at the same time | equal `scheduledTime` | Tie broken by appointment id |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-CU01-01 | CIP typed with spaces | `" CLM-0001 "` | Trimmed, same list as `CLM-0001` |
| EG-CU01-02 | CIP in another case | `clm-0001` | `NoSuchElementException` (exact match) |
| EG-CU01-03 | Request without a slot yet | `REQUESTED`, no time | Listed after the scheduled ones |

## CU02 · Confirm appointment — `confirmAppointment(appointmentId, cip)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU02-01 | Own `SCHEDULED` appointment | `APT-0001` | Status `CONFIRMED` |
| EP-CU02-02 | Another patient's appointment | `APT-0009` of `CLM-0002` | `UnauthorizedAppointmentAccessException`, unchanged |
| EP-CU02-03 | Unknown appointment | `APT-9999` | `NoSuchElementException` |
| EP-CU02-04 | Missing id or CIP | `null`, `""`, `"  "` | `IllegalArgumentException` |
| EP-CU02-05 | Own appointment not `SCHEDULED` | each of the other 5 statuses | `IllegalStateException` |

### Error guessing

| ID | Guess | Expected result |
|---|---|---|
| EG-CU02-01 | Confirm the same appointment twice | Second call `IllegalStateException` |
| EG-CU02-02 | Confirm after cancelling | `IllegalStateException` |

## CU03 · Request reschedule — `requestReschedule(request, cip)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU03-01 | Own `SCHEDULED` or `CONFIRMED`, future time, reason | `NOW + 7 days`, `"Exam week"` | `RESCHEDULE_REQUESTED`, slot kept, request queued |
| EP-CU03-02 | Own appointment in another status | `REQUESTED`, `RESCHEDULE_REQUESTED`, `CANCELLED`, `COMPLETED` | `IllegalStateException`, nothing queued |
| EP-CU03-03 | Requested time in the past | `NOW - 1 day` | `IllegalArgumentException` |
| EP-CU03-04 | Missing justification | `null`, `""`, `"  "` | `IllegalArgumentException` |
| EP-CU03-05 | Another patient's appointment | `APT-0009` | `UnauthorizedAppointmentAccessException` |
| EP-CU03-06 | Unknown appointment | `APT-9999` | `NoSuchElementException` |
| EP-CU03-07 | Contract call without the caller's CIP | `requestReschedule(request)` | `UnauthorizedAppointmentAccessException` (deny by default) |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU03-01 | Requested time just before now | `NOW - 1 min` | `IllegalArgumentException` |
| BVA-CU03-02 | Requested time equal to now | `NOW` | `IllegalArgumentException` (must be strictly later) |
| BVA-CU03-03 | Requested time just after now | `NOW + 1 min` | Accepted |
| BVA-CU03-04 | Shortest valid justification | `"x"` | Accepted |

### Error guessing

| ID | Guess | Expected result |
|---|---|---|
| EG-CU03-01 | Two requests for the same appointment | Second `IllegalStateException`; one request in the queue |
| EG-CU03-02 | Cancel while the request is pending | Allowed, status `CANCELLED` |

## CU04 · Cancel appointment — `cancelAppointment(appointmentId, cip, justification)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-CU04-01 | Own open appointment | `REQUESTED`, `SCHEDULED`, `CONFIRMED`, `RESCHEDULE_REQUESTED` | `CANCELLED` with the reason; still listed (D-015) |
| EP-CU04-02 | Own closed appointment | `CANCELLED`, `COMPLETED` | `IllegalStateException` |
| EP-CU04-03 | Missing justification | `null`, `""`, `"  "` | `IllegalArgumentException` |
| EP-CU04-04 | Another patient's appointment | `APT-0009` | `UnauthorizedAppointmentAccessException`, unchanged |
| EP-CU04-05 | Unknown appointment | `APT-9999` | `NoSuchElementException` |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-CU04-01 | Shortest valid justification | `"x"` | Accepted |
| BVA-CU04-02 | Reason with surrounding spaces | `"  Better  "` | Stored trimmed as `"Better"` |

### Error guessing

| ID | Guess | Expected result |
|---|---|---|
| EG-CU04-01 | Cancel twice | Second call `IllegalStateException` |
| EG-CU04-02 | Missing reason and someone else's appointment at once | `IllegalArgumentException` (input is checked first) |

## Traceability summary

| Use case | EP | BVA | EG | Test methods |
|---|---|---|---|---|
| CU01 | 6 | 2 | 3 | `Cu01Consult` |
| CU02 | 5 | – | 2 | `Cu02Confirm` |
| CU03 | 7 | 4 | 2 | `Cu03Reschedule` |
| CU04 | 5 | 2 | 2 | `Cu04Cancel` |
