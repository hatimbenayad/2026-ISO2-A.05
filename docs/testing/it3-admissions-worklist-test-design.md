# IT3 Admissions Booking, Rescheduling, Soft-Cancellation & Staff Worklists Black-Box Test Design

**Issue:** `#153` · **Service Under Test:** `#145` (`AdmissionsService` via `IAdmissionsService` & CU20–CU23 operations)  
**Use Cases Covered:** `CU20` (Slot allocation & booking), `CU21` (Reschedule appointment), `CU22` (Non-destructive soft cancellation per `D-015`), `CU23` (Daily staff worklist dispatching)  
**Test Suite:** `server/src/test/java/es/uclm/esi/iso2/server/admissions/blackbox/AdmissionsBlackBoxTest.java`

---

## 1. Test Environment & Fixed Fixture

- **Clock:** Fixed UTC instant `2026-12-04T10:00:00Z`.
- **Patients:** Active (`PAT-1` / `CLM-0001`, `PAT-2` / `CLM-0002`) and discharged (`PAT-3` / `CLM-0003`).
- **Diagnostic Orders:** Seeded in `InMemoryOrderRepository` across `URGENT`, `PREFERENTIAL`, and `ROUTINE` clinical priority tiers.
- **Rules Verified:** Slot overlap exclusion `[start, end)`, `D-015` non-destructive cancellation (`CANCELLED` status + audit reason + slot release + order revert to `ORDERED`), and priority-ordered worklists.

---

## 2. Equivalence Partitions (EP) & Boundary Value Analysis (BVA)

| ID | Technique | Scenario / Input Class | Representative Input / Boundary | Expected Outcome |
| :--- | :--- | :--- | :--- | :--- |
| **EP-BOOK-01** | EP | Valid slot booking for `ORDERED` procedure | `CLM-0001`, `ORD-1`, `MRI-01`, `09:00–09:45` | Appointment `SCHEDULED`, slot active, order moves to `SCHEDULED` |
| **EP-BOOK-02** | EP | Unknown or discharged patient | `UNKNOWN` / `CLM-0003` | Rejects booking (`NoSuchElementException` / `IllegalStateException`) |
| **EP-BOOK-03** | EP | Order not in `ORDERED` status or missing | `ORD-PERF` (`PERFORMED`), `ORD-999` | Rejects booking (`IllegalStateException` / `NoSuchElementException`) |
| **EP-BOOK-04** | EP | Null/blank required identifiers | Blank `roomNumber`, `null` `RoomType` | Throws `IllegalArgumentException` |
| **BVA-SLOT-01** | BVA | Exact adjacent boundary (`prevEnd == nextStart`) | Slot1 `09:00–09:45`, Slot2 `09:45–10:30` | Allowed (no overlap conflict) |
| **BVA-SLOT-02** | BVA | Minimal 1-minute overlap (`nextStart < prevEnd`) | Slot1 `09:00–09:45`, Slot2 `09:44–10:15` | Throws `IllegalStateException` (Slot conflict) |
| **BVA-SLOT-03** | BVA | Zero-length or inverted interval (`end <= start`) | `start == end` (`09:00–09:00`) & `end < start` | Throws `IllegalArgumentException` |
| **BVA-SLOT-04** | BVA | Exact identical window on different room | `MRI-01` & `MRI-02` both `09:00–09:45` | Allowed concurrently across rooms |
| **EP-RESCHED-01** | EP | Move `SCHEDULED`/`CONFIRMED` booking to free slot | Free target `11:00–11:30` with justification | Old slot released (retained in audit), new slot active |
| **EP-RESCHED-02** | EP | Target slot overlaps another patient's booking | Occupied `11:00–11:30` | Throws `IllegalStateException`; original slot untouched |
| **EP-RESCHED-03** | EP | Self-room partial shift overlapping own old slot | `10:00–10:30` -> `10:15–10:45` | Allowed cleanly (own old slot excluded from conflict check) |
| **EP-RESCHED-04** | EP | Reschedule `CANCELLED` or `COMPLETED` appointment | Closed appointment | Throws `IllegalStateException` |
| **EP-CANCEL-01** | EP | Valid soft cancellation with justification (`D-015`) | `SCHEDULED` booking + `"Patient request"` | Status `CANCELLED`, reason saved, slot freed, order reverted to `ORDERED` |
| **EP-CANCEL-02** | EP | Blank or missing cancellation justification | `""` or whitespace | Throws `IllegalArgumentException` |
| **EP-CANCEL-03** | EP | Double cancellation or completed booking | Already `CANCELLED` / `COMPLETED` | Throws `IllegalStateException` |
| **EP-WORK-01** | EP | Worklist strict clinical priority sort (CU23) | Unordered slots (`ROUTINE` 08:00, `PREFERENTIAL` 09:00, `URGENT` 14:00 & 10:00) | Sorted strictly: `[URGENT@10:00, URGENT@14:00, PREF, ROUTINE]` |
| **EP-WORK-02** | EP | Cancelled/released slots excluded from worklist | 1 cancelled booking + 1 active booking on date | Only active order included in generated `WorklistDto` |
| **EP-WORK-03** | EP | Invalid technician ID or null date / empty schedule | Blank technician, `null` date, date with no bookings | `IllegalArgumentException` on null/blank; empty list on quiet day |

---

## 3. Error Guessing Cases

| ID | Error Hypothesis | Condition Verified | Expected Result |
| :--- | :--- | :--- | :--- |
| **EG-ADM-01** | Rebooking a freed slot & reverted order | Cancel `ORD-1` in `09:00–09:45`, then rebook `ORD-1` into exact same `09:00–09:45` | Succeeds cleanly because `D-015` release freed slot & restored `ORDERED` |
| **EG-ADM-02** | Bed allocation & active admission conflict (`CU19`) | Admit two different patients into same bed or admit same patient twice | Rejects conflict via `IllegalStateException`; frees bed upon `dischargePatient` |
| **EG-ADM-03** | Whitespace padding around inputs | Inputs passed as `" MRI-01 "`, `" CLM-0001 "` | Trimmed deterministically so slot queries & equality match cleanly |
