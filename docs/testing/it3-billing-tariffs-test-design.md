# IT3 Tariffs, Insurance Authorization, Invoicing & Admission Incidents Black-Box Test Design

**Issue:** `#155` · **Service Under Test:** `#146` (`BillingService` via `IBillingService`)  
**Use Cases Covered:** `CU24`–`CU26` as scoped in `#146` (tariff calculation, insurance authorization, invoicing, admission incident logging)  
**Specification Source:** `IBillingService` contract in `common-contracts` and the business rules documented in the `#146` pull request  
**Test Suite:** `server/src/test/java/es/uclm/esi/iso2/server/billing/blackbox/BillingBlackBoxTest.java`

---

## 1. Test Environment & Fixed Fixture

- **Clock:** Fixed UTC instant `2026-12-07T10:00:00Z`.
- **Tariffs:** `CT-001` (CT, base `100.00`, urgent ×`1.50`), `MRI-001` (MRI, base `33.335`, urgent ×`1.25`), `US-001` (ULTRASOUND, base `0.00`, urgent ×`2.00`).
- **Insurance policies:** `POL-FULL` (100 %, active), `POL-80` (80 %, active), `POL-ZERO` (0 %, active), `POL-INACTIVE` (50 %, inactive).
- **Orders:** seeded in `InMemoryOrderRepository` per test, with the status and priority each case needs.
- **Rules Verified:** `BigDecimal` with `RoundingMode.HALF_UP` and scale 2 (AGENTS.md), urgent multiplier, only `PERFORMED`/`REPORTED` orders billable, one invoice per order, insurance coverage deduction, non-destructive incident log (`D-015`).

---

## 2. Equivalence Partitions (EP) & Boundary Value Analysis (BVA)

| ID | Technique | Scenario / Input Class | Representative Input / Boundary | Expected Outcome |
| :--- | :--- | :--- | :--- | :--- |
| **EP-TAR-01** | EP | Known procedure, routine | `CT-001`, `false` | `100.00` |
| **EP-TAR-02** | EP | Known procedure, urgent | `CT-001`, `true` | `150.00` (base × urgent multiplier) |
| **EP-TAR-03** | EP | Unknown procedure code | `XX-999` | Throws `NoSuchElementException` |
| **EP-TAR-04** | EP | Null / empty / blank procedure code | `null`, `""`, `" "` | Throws `IllegalArgumentException` |
| **BVA-TAR-01** | BVA | Rounding at the half-cent boundary | `MRI-001` routine (`33.335`), urgent (`41.66875`) | `33.34` and `41.67` (`HALF_UP`) |
| **BVA-TAR-02** | BVA | Zero base rate | `US-001`, routine and urgent | `0.00` in both cases |
| **EP-INS-01** | EP | Registered active policy | `POL-80`, `CT-001` | Approved, insurer kept, coverage `80`, approval code `APR-nnnn` matching `AUTH-nnnn`, authorization stored |
| **EP-INS-02** | EP | Registered inactive policy | `POL-INACTIVE`, `CT-001` | Not approved, insurer kept, coverage `0`, no approval code |
| **EP-INS-03** | EP | Unregistered policy | `POL-NONE`, `CT-001` | Not approved, insurer `UNKNOWN`, coverage `0` |
| **EP-INS-04** | EP | Procedure without tariff | `POL-80`, `XX-999` | Throws `NoSuchElementException` |
| **EP-INS-05** | EP | Null / blank policy number or procedure code | `null`, `" "` | Throws `IllegalArgumentException` |
| **EP-INV-01** | EP | Self-pay, `PERFORMED` routine order | `ORD-1` (CT), policy `null` | `100.00`, `ISSUED`, issue date = clock, no policy number, invoice stored |
| **EP-INV-02** | EP | `REPORTED` order | `ORD-2` (CT) | Invoice issued |
| **EP-INV-03** | EP | Non-billable order status | `ORDERED`, `SCHEDULED`, `CANCELLED` | Throws `IllegalStateException` |
| **EP-INV-04** | EP | Unknown order / modality without tariff | `ORD-999` / `XRAY` order | Throws `NoSuchElementException` |
| **EP-INV-05** | EP | `URGENT` order, self-pay | `ORD-U` (CT, `URGENT`) | `150.00` |
| **EP-INV-06** | EP | Order already invoiced | Second invoice for `ORD-1` | Throws `IllegalStateException` |
| **EP-INV-07** | EP | Non-approved policy | `POL-INACTIVE`, `POL-NONE` | Throws `IllegalStateException`; no invoice stored |
| **EP-INV-08** | EP | Null / blank patient CIP or order number | `null`, `" "` | Throws `IllegalArgumentException` |
| **BVA-INV-01** | BVA | Minimum coverage (0 %) | `POL-ZERO`, CT routine | `100.00` |
| **BVA-INV-02** | BVA | Maximum coverage (100 %) | `POL-FULL`, CT routine | `0.00` |
| **BVA-INV-03** | BVA | Intermediate coverage, routine and urgent | `POL-80`, CT routine / urgent | `20.00` / `30.00` |
| **EP-ADI-01** | EP | Valid admission incident | `ADM-1`, `"Delay in admission"`, `STAFF-1` | Incident `ADM-INC-0001`, recorded at clock time, stored |
| **EP-ADI-02** | EP | Null / blank admission id, description or reporter | `null`, `" "` | Throws `IllegalArgumentException` |

---

## 3. Error Guessing Cases

| ID | Error Hypothesis | Condition Verified | Expected Result |
| :--- | :--- | :--- | :--- |
| **EG-BIL-01** | Whitespace padding around inputs | `" CT-001 "`, `" ORD-1 "`, `" ADM-1 "` | Trimmed; same result as without spaces |
| **EG-BIL-02** | Case-sensitive codes | `ct-001` | Throws `NoSuchElementException` (codes are exact) |
| **EG-BIL-03** | Blank policy treated as insurance | `generateInvoice` with policy `"  "` | Self-pay, `100.00`, no policy number |
| **EG-BIL-04** | Failed invoice leaves the order blocked | `POL-INACTIVE` rejected, then self-pay retry on the same order | Retry succeeds (the failed attempt stored no invoice) |
| **EG-BIL-05** | Incidents overwrite each other | Two incidents for `ADM-1` | Two distinct ids, both retained (`D-015`) |
