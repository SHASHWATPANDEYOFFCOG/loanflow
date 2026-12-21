# LoanFlow: 3-minute demo script

Start the stack (`docker compose up --build`, or the local dev commands in the [README](README.md)) and open http://localhost:4200. Every demo account uses the password `Password@123`. The login page has one-click buttons for each of them.

Tip: use a normal window for applicants and a private window for staff, so both sessions stay signed in.

---

### 0:00 – The pitch (15 s)

> "Millions of people in India earn regularly through UPI or gig work but have no credit history, so banks reject them without explaining why. LoanFlow scores their actual cash flow, explains every decision, and tells rejected applicants exactly what would get them to yes."

### 0:15 – A thin-file applicant gets scored (50 s)

1. Sign in as **Arjun** (`arjun@loanflow.in`), a gig worker for a food-delivery app.
2. The overview shows a draft waiting on him. Click **Continue** to reopen the 5-step wizard.
3. **Step 2, Income & statement:** choose **Account Aggregator**, give consent, and the statement is fetched and categorised. A FairScore of **780 (Good)** appears straight away.
   - Point out: "No bureau score is used. This comes from 6 months of income regularity, bill payments and savings."
4. Click through **Documents** to **Review**. Try **Submit** without ticking the declaration (it's blocked), tick it, then submit.
5. The status is now **Submitted**, with an expected decision time based on the SLA.

### 1:05 – Explainability (30 s)

1. Open **FairScore** in the sidebar.
2. Show the gauge, the band and the factor list. Each factor shows how many points it added or removed, with a plain-language reason.
3. Say: "Gender, religion, caste, marital status, age and pincode are never inputs, and every score is written to an audit log with the model version."

### 1:35 – The bank side (40 s)

1. In the private window, sign in as **Neha, loan officer** (`officer@loanflow.in`).
2. **Review queue:** use the presets (*New & unassigned*, *Assigned to me*, *SLA breached*), filters and sort by FairScore. Everything is server-side and paged.
3. Open Arjun's application → **Pick up**. Show the review workspace: affordability bar, statement breakdown, model recommendation.
4. **Approve** without a comment (blocked: a comment is required), add a comment, then approve.
   - "At ₹1,00,000 this is under the ₹10 lakh threshold, so a manager disburses it next. Above ₹10 lakh it needs a second, manager approval. That rule lives in one state machine."
5. Open **Karthik Iyer**'s application (irregular income, bounces, betting spend; EMI well over half his income). **Pick up** → **Reject** with a reason code.
6. Back in Arjun's window, the bell shows the new notification, and the timeline shows every step with who did it and when.

### 2:15 – Path to Yes and What-if (30 s)

1. Sign in as **Karthik** (`karthik@loanflow.in`). His application has just been **rejected**.
2. Open it. Instead of a dead end there is a **Path to Yes** card: the maximum affordable amount, a longer tenure, or the co-applicant income needed.
3. Click **Fine-tune in the simulator**. Drag the amount down: the EMI updates instantly, and the eligibility and simulated FairScore refresh.
4. Click **Apply with these numbers**. The wizard opens pre-filled.

### 2:45 – Manager view (15 s)

1. Sign in as **Manager** (`manager@loanflow.in`).
2. **Dashboard:** pipeline by status, approval rate, monthly volume, average decision time.
3. **SLA monitor:** breached and due-soon applications. Click **Run check now** to escalate breaches and reassign work that has been stuck for twice its budget.

### 3:00 – Close

> "Spring Boot with a state-machine workflow and an explainable scoring engine, an Angular 20 front end, PostgreSQL, Redis and Docker, with tests and CI. The performance work is written up in PERFORMANCE.md."

---

**If you have extra time:** show **Admin** (`admin@loanflow.in`) → *Audit* for the score audit log and the transition history, and Swagger UI at http://localhost:8080/swagger-ui.html.
