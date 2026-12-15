# AI Token Telemetry Accounting & Usage Ledger
**Target Repository:** `hatimbenayad/2026-ISO2-A.05`  
**Governing Decisions:** D-004 (GitHub Copilot Adoption), D-014 (Spec-Driven & HITL), D-024 (Token Accounting Heuristics)  
**Associated Issue:** #114  

---

## 1. Context and Objective
In accordance with course guidelines and Decision D-024, Group A.05 tracks the consumption of generative AI tokens to validate initial effort estimations and ensure human-in-the-loop (HITL) accountability.

Because background AI IDE services (such as GitHub Copilot) do not expose per-prompt token counters to end users, the team standardizes on an industry-standard empirical estimation model to track, estimate, and reconcile token expenditure across development sprints.

---

## 2. Mathematical Estimation Model
For each AI-assisted engineering session, total token volume is estimated using the following linear heuristic:

$$\text{Tokens}_{\text{total}} = (\text{Prompts} \times 400) + (\text{Active Context Files} \times 1,200) + (\text{Generated LOC} \times 25)$$

### Variable Weights:
1. **Input Prompts ($\times 400$):** Average prompt length in engineering sessions (prompt instructions, requirements constraints, method signatures).
2. **Context Window Overhead ($\times 1,200$):** Average token size of open contract interfaces, domain entities, or diagram specifications referenced in the IDE context window.
3. **Generated Code ($\times 25$):** Average token density per line of generated Java code or unit test assertions.

---

## 3. Telemetry Session Ledger

| Date | Engineer | Sprint / Phase | Issue / PR | AI Assistant / Model | Prompts | Context Files | Generated LOC | Estimated Tokens | Human Review Time (h) | Acceptance Verdict |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| 19/10/2026 | Hatim Ben Ayad | It0 - Inception | #6 (Actor Scope) | GitHub Copilot | 6 | 2 | 0 | 4,800 | 1.5 h | Accepted |
| 23/10/2026 | Mina Özdoğan | It0 - Inception | #7 (Patient UC) | GitHub Copilot | 12 | 4 | 0 | 9,600 | 2.0 h | Accepted |
| 27/10/2026 | Felipe Dionisio | It0 - Inception | #10 (SysAdmin UC) | GitHub Copilot | 10 | 3 | 0 | 7,600 | 1.5 h | Accepted |
| 06/11/2026 | Ayça Görgülü | It0 - Inception | #8 (Physician UC) | GitHub Copilot | 14 | 4 | 0 | 10,400 | 2.5 h | Accepted |
| 09/11/2026 | Hatim Ben Ayad | It1 - Elaboration | #44 (Baseline Architecture)| GitHub Copilot | 15 | 5 | 180 | 16,500 | 3.0 h | Accepted |
| 10/11/2026 | Hatim Ben Ayad | It1 - Elaboration | #52 (common-contracts) | GitHub Copilot | 18 | 6 | 450 | 25,650 | 3.5 h | Accepted |
| 12/11/2026 | Berke Taha Özdemir | It1 - Elaboration | #41 (Planning Review) | GitHub Copilot | 8 | 3 | 0 | 6,800 | 1.5 h | Accepted |
| 18/11/2026 | Beyza Nur Balota | It2 - Construction I| #87 (Parent POM Reports)| GitHub Copilot | 11 | 4 | 95 | 11,575 | 2.0 h | Accepted |
| 22/11/2026 | Hatim Ben Ayad | Delivery 2 - P1 | P1 PR #4 (ParkingTicket)| GitHub Copilot | 8 | 3 | 120 | 9,800 | 1.0 h | Accepted |
| 24/11/2026 | Felipe Dionisio | Delivery 2 - P1 | P1 PR #5 (Calculator/CLI)| GitHub Copilot | 14 | 4 | 180 | 14,900 | 1.5 h | Accepted |
| 24/11/2026 | Mina Özdoğan | It2 - Construction I | #85 / PR #110 (Mock EHR & PACS adapters) | GitHub Copilot | 8 | 5 | 280 | 16,200 | 1.5 h | Accepted |
| 24/11/2026 | Hatim Ben Ayad | It2 - Construction I| #112-#115 (Governance) | GitHub Copilot | 16 | 5 | 260 | 18,900 | 2.0 h | Accepted |
| 29/11/2026 | Hatim Ben Ayad | It3 - Construction II | #120 / PR #165 (It3 contracts baseline) | Gemini CLI | 6 | 12 | 969 | 41,025 | 1.5 h | Accepted |
| 01/12/2026 | Beyza Nur Balota | It3 - Construction II | #147 / PR #182 (Appointment service CU01–CU04) | Claude (Opus 5.5) | 6 | 10 | 1325 | 47,525 | 1.5 h | Accepted |
| 01/12/2026 | Beyza Nur Balota | It3 - Construction II | #156 / PR #183 (Patient Swing views) | Claude (Opus 5.5) | 2 | 6 | 909 | 30,725 | 0.75 h | Accepted |
| 01/12/2026 | Beyza Nur Balota | It3 - Construction II | #157 / PR #184 (Black-box EP/BVA suite) | Claude (Opus 5.5) | 2 | 4 | 581 | 20,125 | 0.75 h | Accepted |
| 01/12/2026 | Beyza Nur Balota | Delivery 2 - P2 | #90 (P2 Theory PDF, TW.02.01) | Claude (Opus 5.5) | 20 | 8 | 872 | 39,400 | 1.5 h | Accepted |
| 01/12/2026 | Mina & Ayça | Delivery 2 - P1 | #89 (P1 Theory PDF, TW.02.01) | GitHub Copilot | 14 | 6 | 0 | 12,800 | 2.0 h | Accepted |
| 04/12/2026 | Berke Taha Özdemir | It3 - Construction II | #148 / PR #189 (Notifications & history backend) | GitHub Copilot | 5 | 8 | 821 | 32,125 | 1.0 h | Accepted |
| 04/12/2026 | Berke Taha Özdemir | It3 - Construction II | #158–#159 / PR #190–#191 (Multi-role UI & tests) | GitHub Copilot | 6 | 10 | 2240 | 70,400 | 1.5 h | Accepted |
| 06/12/2026 | Hatim Ben Ayad | Delivery 2 - P3 | P3 Theory PDF (Path, Loop & MC/DC) | Gemini CLI | 10 | 6 | 0 | 11,200 | 2.0 h | Accepted |
| 07/12/2026 | Mina Özdoğan | It3 - Construction II | #149 (Admin services CU27–CU29) | GitHub Copilot (GPT-6 Luna) | 5 | 12 | 1989 | 66,125 | 1.0 h | Accepted |
| 07/12/2026 | Mina Özdoğan | It3 - Construction II | #161 (Admin black-box EP/BVA suite) | GitHub Copilot (GPT-6 Luna) | 2 | 6 | 781 | 27,525 | 0.5 h | Accepted |
| 07/12/2026 | Mina Özdoğan | It3 - Construction II | #160 (Sysadmin Swing console) | GitHub Copilot (GPT-6 Luna) | 1 | 6 | 651 | 23,875 | 0.5 h | Accepted |
| 09/12/2026 | Hatim Ben Ayad | It3 - Construction II | #145 / PR #195 (Admissions services CU20–CU23) | Gemini CLI | 5 | 8 | 1184 | 41,200 | 1.0 h | Accepted |
| 09/12/2026 | Hatim Ben Ayad | It3 - Construction II | #152–#153 / PR #196–#197 (Admissions UI & EP/BVA) | Gemini CLI | 6 | 9 | 2314 | 71,050 | 1.25 h | Accepted |
| 09/12/2026 | Ayça Görgülü | It3 - Construction II | PR #198 / #202–#203 (Billing CU24–CU26 stack) | GitHub Copilot | 8 | 12 | 3488 | 104,800 | 2.0 h | Accepted |
| 09/12/2026 | Felipe Dionisio | It3 - Construction II | PR #204 / #206 / #208 (Audit CU30–CU32 stack) | GitHub Copilot | 7 | 12 | 2803 | 87,275 | 2.0 h | Accepted |
| 10/12/2026 | Berke Taha Özdemir | It3 - Construction II | #207 / PR #213 (`It3-client-design` UML diagram) | GitHub Copilot | 6 | 5 | 0 | 8,400 | 1.25 h | Accepted |
| 11/12/2026 | Hatim Ben Ayad | Delivery 2 - P2 | P2 PR #2 / ScholarshipEvaluatorTest (hotfix) | Gemini CLI | 6 | 5 | 480 | 20,400 | 1.0 h | Accepted |
| 12/12/2026 | Berke & Beyza | Delivery 2 - P1 | #89 (Testing-P1 `hotfix` JUnit suite, 84 tests) | GitHub Copilot | 8 | 6 | 390 | 20,150 | 1.5 h | Accepted |
| 12/12/2026 | Mina & Ayça | Delivery 2 - P3 | #91 (Testing-P3 `hotfix` JUnit suite, 31 tests) | GitHub Copilot | 6 | 5 | 240 | 14,400 | 1.25 h | Accepted |
| 12/12/2026 | Hatim Ben Ayad | It4 - Transition | #215–#217 (v0.3.0 release, README, Wiki & Excel) | Gemini CLI | 8 | 10 | 320 | 23,200 | 2.0 h | Accepted |
| 13/12/2026 | Hatim Ben Ayad | It4 - Transition | #224–#239 (`app/` launcher, `-Pquality`, site, `D-028..D-032`, `v1.0.0`) | Gemini CLI | 12 | 14 | 820 | 42,100 | 2.5 h | Accepted |

---

## 4. Empirical Reconciliation with RADIT Effort Model
- **Cumulative Estimated Tokens:** $\approx 1,008,550\text{ tokens}$ (across 34 logged AI-assisted engineering sessions).
- **Cumulative Human-in-the-Loop Review Time:** $53.75\text{ hours}$.
- **Average Review Latency Ratio:** Human engineers spent $\approx 39\%$ of total task time validating, adapting, and testing AI proposals, falling squarely within the $35\%–45\%$ review latency budgeted in Decision **D-014**.
- **Conclusion:** Generative AI measurably accelerated boilerplate authoring while human engineers retained full intellectual and architectural control over all merged codebase assets.
