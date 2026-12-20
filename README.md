# LoanFlow

**Loan application & approval tracker with FairScore: explainable, cash-flow-based credit assessment for people who are new to credit.**

Spring Boot 3 · Angular 17 · PostgreSQL · Redis · Docker · GitHub Actions

> Work in progress. The full README (architecture, workflow diagram, setup, API table, design decisions) lands with the first complete build.

## The problem

Millions of people in India (students, gig and delivery workers, freelancers, small shop owners) earn regularly, often through UPI, but have no credit bureau history. Banks reject them or push them towards risky instant-loan apps, usually with no explanation.

## The idea: FairScore

- Scores applicants on real cash-flow behaviour from their bank statement (income regularity, bill payments, savings)
- Explains every decision in plain language
- Gives rejected applicants a **Path to Yes**: the exact changes that would make them eligible
- Excludes protected attributes (gender, religion, caste, marital status, pincode) by design and audits every score
- Tracks SLAs so no application sits silently

## License

MIT
