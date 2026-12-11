# IT3 Notifications, Clinical History, and PDF Export Black-Box Test Design

Issue: **#159**

Use cases covered: **CU05 automated notifications**, **CU06 clinical history and signed PDF export**, **CU07 clinical incident reporting**, **CU08 satisfaction surveys**, **CU09 clinical preparation guidelines**.

## Equivalence partitions

| Partition ID | Input / state class | Representative values | Expected result |
|---|---|---|---|
| EP-NOTIF-01 | Multi-channel patient alert | `REMINDER`, `APPOINTMENT_RESCHEDULED`, `PREPARATION_ALERT` | Stored and dispatched to both mock Email and mock SMS channels (`count = 2`) |
| EP-NOTIF-02 | Email-only report alert | `REPORT_PUBLISHED` | Stored and dispatched only to mock Email channel (`count = 1`) |
| EP-NOTIF-03 | Invalid notification input | `null` notification, blank ID, blank recipient CIP, blank message | `IllegalArgumentException` |
| EP-HIST-01 | Patient with mixed report states | One `DRAFT`, one `FINALIZED`, one `ARCHIVED` report | Only `FINALIZED` reports appear in clinical history |
| EP-PDF-01 | Authorized patient exporting signed report | Matching `patientCip` and `FINALIZED` report | Valid `%PDF-1.4` byte stream ending with `%%EOF` |
| EP-PDF-02 | Unauthorized patient requesting export | Different `requestingPatientCip` | `SecurityException` |
| EP-PDF-03 | Non-existent report export | `REP-UNKNOWN` | `NoSuchElementException` |
| EP-INC-01 | Valid patient incident submission | Non-blank incident ID, patient CIP, description | Persisted and returned for the patient |
| EP-SRV-01 | Valid satisfaction survey | Rating in `[1, 5]` with unique order number | Persisted and retrievable per patient |
| EP-SRV-02 | Duplicate survey for same order | Same `patientCip` and `orderNumber` submitted twice | `IllegalStateException` |
| EP-PREP-01 | Known procedure code (case-insensitive) | `ct-contrast`, `MRI-BRAIN`, `us-abdomen`, `XRAY-CHEST` | Returns matching `PreparationGuidelineDto` |
| EP-PREP-02 | Unknown procedure code | `UNKNOWN-PROC` | `NoSuchElementException` |

## Boundary-value analysis

| Partition ID | Boundary / state | Representative values | Expected result |
|---|---|---|---|
| BVA-SRV-01 | Survey rating below lower bound | `ratingScore = 0`, `-1` | `IllegalArgumentException` |
| BVA-SRV-02 | Survey rating exact valid bounds | `ratingScore = 1`, `ratingScore = 5` | Accepted and persisted |
| BVA-SRV-03 | Survey rating above upper bound | `ratingScore = 6`, `100` | `IllegalArgumentException` |
| BVA-PDF-01 | Report lifecycle state boundary | `DRAFT` (rejected), `FINALIZED` (allowed), `ARCHIVED` (rejected) | Only `FINALIZED` produces PDF; others throw `IllegalStateException` |
| BVA-PDF-02 | PDF ASCII & escape character boundaries | ASCII 31 (`0x1F`), ASCII 32 (`' '`), ASCII 126 (`'~'`), ASCII 127 (`0x7F`), `(`, `)`, `\` | Control chars become spaces, non-ASCII becomes `?`, PDF metacharacters are escaped |
| BVA-NOTIF-01 | Notification read-state transition | Unread (`false`) -> `markNotificationAsRead` -> Read (`true`); unknown ID | Unread list shrinks from 1 to 0; unknown ID returns `false` |

## Additional validation partitions

All mandatory identifier and query parameters reject `null`, empty, and whitespace-only values with `IllegalArgumentException`.
Leading and trailing whitespace on patient CIPs, report IDs, and procedure codes is trimmed prior to lookup.
Reports whose `impression` is blank fall back to `findings` in clinical history summaries, and reports with `null`
finalization timestamps fall back to their creation timestamp.

## Test classes

- `NotificationsAndPdfBlackBoxTest`
- `NotificationDispatcherTest`
- `ReportPdfGeneratorTest`
- `NotificationHistoryServiceTest`