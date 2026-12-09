# IT3 Audit Trail and System Metrics Black-Box Test Design

Issue: **#163** · Services under test: **#150** (`AuditTrailService`, `BackupService`, `AdapterConfigurationService`)

Use cases covered: **CU30 database snapshot backup**, **CU31 external adapter endpoint configuration**,
**CU32 security audit trail and throughput metrics**.

Test class: `server/src/test/java/es/uclm/esi/iso2/server/audit/blackbox/AuditMetricsBlackBoxTest.java`
(JUnit 6 / Jupiter). Every test's `@DisplayName` starts with the ids it covers, so a Surefire or JaCoCo report can be
traced back to this table.

## Approach

The tests only call the public operations of the three services. The clock and the database snapshot are test
doubles, because they are the edges of the system; every audit entry is written through `record` with the clock set
to the time we need. Each invalid value goes in its own test with the rest of the input valid, so that a failure
points to one cause. Boundaries are tested with the value just below, the limit and the value just above.

## Test fixture

Fixed clock: **2026-12-08 10:00** (`NOW`). Day of the seeded entries: **2026-12-07**.

| # | Time | Actor | Action |
|---|---|---|---|
| 1 | 07:59:59 | `admin` | `DATABASE_BACKUP` |
| 2 | 08:00:00 | `admin` | `CONFIGURE_ADAPTER` |
| 3 | 12:00:00 | `jlopez` | `LOGIN` |
| 4 | 20:00:00 | `admin` | `LOGIN` |
| 5 | 20:00:01 | `system` | `DATABASE_BACKUP` |

Database snapshot: the text `patients=3;orders=5`. The double can be told to fail or to return nothing.

## Test variables

| Variable | Kind | Domain |
|---|---|---|
| `from`, `to` | input | both given with `from <= to` · `to < from` · one or both `null` |
| `actorId` (query) | input | existing · unknown · `null` / blank |
| `actorId`, `action` (record) | input | text · `null` / blank |
| `administratorId` | input | text · `null` / blank |
| snapshot source | environment | returns data · throws · returns `null` |
| `adapterCode` | input | `SSO`, `EHR`, `ADMISSIONS`, `PACS` · unknown · blank |
| `serviceUrl` | input | absolute http(s) URL · other scheme · no scheme · no host · blank |
| `timeoutSeconds` | input | 1..120 (assumption of #150; the contract only requires > 0) |
| `retryAttempts` | input | 0..5 (assumption of #150; the contract only requires >= 0) |

## CU32 · Audit trail — `record(...)`, `queryAuditLog(from, to, actorId)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-LOG-01 | No filter | `null`, `null`, `null` | The 5 entries, oldest first |
| EP-LOG-02 | Existing actor | `jlopez` | Entry 3 only |
| EP-LOG-03 | Unknown actor | `nobody` | Empty list, not an error |
| EP-LOG-04 | No actor | `null`, `""`, `"  "` | Every user |
| EP-LOG-05 | Period that ends before it starts | `to = from - 1 h` | `INVALID_PERIOD` |
| EP-LOG-06 | Consulting the trail | Query and metrics | The trail still has 5 entries |
| EP-LOG-07 | Recording without actor or action | `null`, `"  "` | `IllegalArgumentException`, nothing written |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-LOG-01 | Start of the period | `from` = 08:00:00 | 07:59:59 out, 08:00:00 in |
| BVA-LOG-02 | End of the period | `to` = 20:00:00 | 20:00:00 in, 20:00:01 out |
| BVA-LOG-03 | Length of the period | `to = from` · `to = from - 1 s` | Entries of that exact second · `INVALID_PERIOD` |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-LOG-01 | Actor typed with spaces | `" admin "` | Same as `admin` |
| EG-LOG-02 | Actor in another case | `ADMIN` | Empty list (exact match) |
| EG-LOG-03 | Two entries in the same second | Same time, two actors | Ordered by entry id |
| EG-LOG-04 | Changing the returned list | `clear()` on the result | `UnsupportedOperationException`, trail unchanged |

## CU32 · Throughput metrics — `throughput(from, to)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-MET-01 | Period with entries | 08:00 to 20:00 | 3 entries: `CONFIGURE_ADAPTER` 1, `LOGIN` 2; `0.25` per hour |
| EP-MET-02 | Entries outside the period | Entries 1 and 5 | Not counted |
| EP-MET-03 | Missing limit | `from = null` · `to = null` | `MISSING_DATA` |
| EP-MET-04 | Period that ends before it starts | `to = from - 1 min` | `INVALID_PERIOD` |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-MET-01 | Length of the period (2 entries) | 59 · 60 · 61 · 120 min | `2.00` · `2.00` · `1.97` · `1.00` (under one hour counts as one hour) |
| BVA-MET-02 | Rounding | 1 entry in 8 h = 0.125 | `0.13` (half-up) |
| BVA-MET-03 | Number of entries in one hour | 0 · 1 | `0.00` · `1.00` |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-MET-01 | Burst in the same second | 10 entries, `from = to` | `10.00`, no division by zero |

## CU30 · Database snapshot backup — `triggerBackup(administratorId)`, `listBackups()`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-BKP-01 | Administrator, source works | `admin` | `COMPLETED` `BKP-0001` with a copy of the data; `DATABASE_BACKUP` audited |
| EP-BKP-02 | Source throws | Locked database | `BACKUP_FAILED`; backup kept as `FAILED`; `DATABASE_BACKUP_FAILED` audited |
| EP-BKP-03 | Source returns nothing | `null` | Same as EP-BKP-02 |
| EP-BKP-04 | Missing administrator | `null`, `""`, `"  "` | `MISSING_DATA`; nothing kept or audited |
| EP-BKP-05 | List of backups | One completed, one failed | Both, oldest first |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-BKP-01 | Size of the data | 0 bytes · 1 byte | `COMPLETED` with size 0 · 1 |

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-BKP-01 | Data changes after the backup | Change the source | The backup keeps the old data |
| EG-BKP-02 | Administrator with spaces | `" admin "` | Stored as `admin` |

## CU31 · External adapter configuration — `configureEndpoint(administratorId, request)`

### Equivalence partitions

| ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-ADP-01 | Each external system | `SSO`, `EHR`, `ADMISSIONS`, `PACS` | Saved; `CONFIGURE_ADAPTER` audited with the system |
| EP-ADP-02 | Code in another case or with spaces | `pacs`, `" Ehr "` | Accepted |
| EP-ADP-03 | Unknown or blank code | `RIS`, `""` | `INVALID_ENDPOINT_CONFIG`; nothing saved or audited |
| EP-ADP-04 | Absolute http or https URL | `http://ehr.local:8080/api`, `https://pacs.local/dicom` | Accepted |
| EP-ADP-05 | Not an absolute http(s) URL | `ftp://pacs.local`, `pacs.local`, `https://`, `""` | `INVALID_ENDPOINT_CONFIG` |
| EP-ADP-06 | Missing request or administrator | `null` request · `null` / blank administrator | `MISSING_DATA` |
| EP-ADP-07 | Configuring a system again | Same system twice | The second replaces the first; systems never configured give `null` |
| EP-ADP-08 | Values the contract refuses | timeout `0`, retries `-1` | The `AdapterEndpointConfigDto` cannot be built (`IllegalArgumentException`) |

### Boundary values

| ID | Boundary | Values | Expected result |
|---|---|---|---|
| BVA-ADP-01 | Timeout (s) | `1`, `2` · `119`, `120` · `121` | Accepted · accepted · `INVALID_ENDPOINT_CONFIG` |
| BVA-ADP-02 | Retry attempts | `0`, `1` · `4`, `5` · `6` | Accepted · accepted · `INVALID_ENDPOINT_CONFIG` |

The values below the lower limits (timeout `0`, retries `-1`) are covered by EP-ADP-08, because the contract does not
let such a request exist.

### Error guessing

| ID | Guess | Values | Expected result |
|---|---|---|---|
| EG-ADP-01 | URL with spaces around it | `"  https://sso.local  "` | Stored without the spaces |
| EG-ADP-02 | Live mode instead of mock | `mockMode = false` | Stored as given (D-012: the server only keeps the setting) |

## Traceability summary

| Use case | EP | BVA | EG | Nested test class |
|---|---|---|---|---|
| CU32 audit trail | 7 | 3 | 4 | `AuditTrail` |
| CU32 metrics | 4 | 3 | 1 | `Metrics` |
| CU30 backup | 5 | 1 | 2 | `Backup` |
| CU31 adapters | 8 | 2 | 2 | `Adapters` |
| **Total** | **24** | **9** | **9** | |
