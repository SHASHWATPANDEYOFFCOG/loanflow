# Performance

This document covers how LoanFlow was optimised, how the "before" code is kept so it can be measured against the "after", and the numbers from a local run.

## TL;DR

Measured with 50,143 loan applications. Times are p50 round trips from a client on the same machine.

| Endpoint | Baseline | Optimised | SQL statements per request (baseline → optimised) |
|---|---|---|---|
| Review queue, page of 20 | 21.4 ms | **13.9 ms** | 31 → **2** |
| Review queue, status + amount filter, sorted by FairScore | 17.5 ms | **12.1 ms** | n/a |
| Manager dashboard (repeat call) | 1,456 ms | **6.6 ms** (cache hit) | 8, loading all 50,143 rows → **0** |
| Manager dashboard (first call, cache empty) | 3,769 ms | 2,700 ms | 8 → 10 grouped aggregates |
| SLA overview | 1,484 ms | **14.1 ms** | n/a |
| Frontend initial bundle | 712 kB raw | **478 kB raw / 125 kB transferred** | n/a |

**About these numbers:** they come from the `dev` profile, which uses in-memory H2 (no network hop) and an in-process cache instead of Redis. N+1 queries are cheap when the database lives inside the JVM, so the review-queue gap here (1.5×) understates what it is on PostgreSQL across a network, where each of the 29 extra round trips costs real latency. The statement counts are the portable result. To get production-like latencies, rerun the same steps on the Docker stack, as described below.

## How before and after are kept comparable

`PERF_BASELINE=true` (`loanflow.performance.baseline-mode`) switches the running application back to the original, unoptimised implementations. Both paths ship in the same build, so a comparison only changes this one flag:

| Area | Baseline (`PERF_BASELINE=true`) | Optimised (default) |
|---|---|---|
| Review queue | `JpaSpecificationExecutor.findAll` returns entities; mapping each row lazily loads the applicant, product, officer and score (an N+1 pattern) | One JPA Criteria **DTO projection** with explicit joins, plus a count query (`LoanSummaryQueryRepositoryImpl`) |
| Dashboard | Loads every application into memory and aggregates in Java streams | A handful of `GROUP BY` aggregate queries, **cached for 5 minutes** (Redis in Docker) and evicted on every status change and SLA check |
| SLA overview | Recomputes average time per stage (a window query over the whole status history) on every request | Live breach, due-soon and on-track counts, with stage durations reused from the cached dashboard aggregate |
| Notifications | Sent inline on the request thread (`SyncLoanNotificationListener`) | `@Async` plus `@TransactionalEventListener(AFTER_COMMIT)`, so slow SMTP cannot slow down an approval, and nothing is sent for a rolled-back transaction |

Other optimisations that are always on:

- **Indexes** (`V2__indexes.sql`): `loan_applications(status, created_at DESC)` for the default queue order, plus indexes on `status`, `applicant_id`, `assigned_officer_id`, `(sla_breached, sla_due_at)` for the SLA scheduler, `notifications(user_id, is_read, created_at DESC)` for the unread badge, and foreign-key indexes on history, documents, statements and scores.
- **`spring.jpa.open-in-view: false`**, so lazy loading cannot quietly happen during JSON serialisation.
- **`@EntityGraph`** on single-application reads, so the detail page loads its associations in one query.
- **Officer workload** for SLA reassignment comes from one grouped query, not one count per officer.
- **Hibernate JDBC batching** (`batch_size: 50`) for the 50k-row seeder.
- **Pagination** on every list endpoint, with a stable `id DESC` tiebreak so pages never repeat or skip rows.
- **Frontend:** every route is lazy-loaded. Chart.js is registered only in the dashboard component, which moved about 235 kB out of the initial bundle. All components use OnPush change detection with signals.

## A bug the measurements found

The first optimised run showed `/api/sla/overview` at **~990 ms**, almost as slow as the baseline. The SLA page polls it, and it was re-running the stage-duration window query over the entire status history on every call. Those averages are the same numbers the dashboard already caches, so the endpoint now reuses them, and the breach counts it returns are still live. Result: **990 ms → 14 ms**. The change is in `OperationsController.slaOverview`, and `OperationsControllerSlaOverviewTest` covers it in both modes.

The baseline run also showed that sorting the queue by `fairScore` returned a 500 in baseline mode, because the entity path is `fairScoreResult.score`. Both modes now accept the same sort keys (`ReviewQueueService.toEntitySort`, tested in `ReviewQueueSortTest`).

## Known remaining cost

The first dashboard call after the cache is evicted still takes about 2.7 s on H2 with 50k rows, and the window query dominates it. The cache absorbs this, because it is evicted only by writes. Next steps if it matters in production:

1. Keep a `stage_durations` summary table updated on each transition instead of using a window function.
2. Refresh the cache in the background on a schedule, instead of evicting it on every write.
3. Check the plan on PostgreSQL first (see below): the `(application_id, changed_at)` index may already make it cheap there.

## Reproduce

### Quick local run (H2, no Docker)

```bash
cd backend
mvn -q package -DskipTests

# Optimised
SPRING_PROFILES_ACTIVE=dev,seed SEED_RECORDS=50000 PERF_BASELINE=false SLA_SCHEDULER_ENABLED=false \
  java -jar target/loanflow.jar
# Baseline: the same command with PERF_BASELINE=true
```

Seeding 50,000 applications takes about 6 seconds. Then time requests, for example with curl:

```bash
TOKEN=$(curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"officer@loanflow.in","password":"Password@123"}' | jq -r .token)

for i in $(seq 1 30); do
  curl -s -o /dev/null -w '%{time_total}\n' -H "Authorization: Bearer $TOKEN" \
    'localhost:8080/api/review-queue?page=0&size=20&sort=createdAt,desc'
done | sort -n | awk '{a[NR]=$1} END {print "p50", a[int(NR/2)+1]*1000 " ms"}'
```

The numbers above came from 3 warm-up calls, then 30 sequential calls (10 in baseline mode) per endpoint.

### Counting SQL statements

Add the `perf` profile (`SPRING_PROFILES_ACTIVE=dev,seed,perf`). It logs every SQL statement (`org.hibernate.SQL`), turns on Hibernate statistics, and flags queries slower than 50 ms. Count the `org.hibernate.SQL` lines one request produces. The JWT filter's single user lookup appears in both modes.

### Production-like run (PostgreSQL + Redis)

```bash
# .env
SPRING_PROFILES_ACTIVE=seed
SEED_RECORDS=50000
PERF_BASELINE=false      # then true for the baseline

docker compose up --build
```

Inspect the query plans in PostgreSQL:

```bash
docker compose exec postgres psql -U loanflow -d loanflow
```

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT a.id FROM loan_applications a
WHERE a.status IN ('SUBMITTED', 'UNDER_REVIEW')
ORDER BY a.created_at DESC LIMIT 20;
-- expect an Index Scan on idx_loan_app_status_created, not a Seq Scan + Sort
```

For load testing, point JMeter or k6 at the same endpoints with a bearer token, for example 50 concurrent users for 60 seconds on `/api/review-queue`. Record throughput and p95 for both values of `PERF_BASELINE`.

### Test environment for the numbers above

Windows 11 laptop, JDK 17, `java -Xmx2g`, `dev` profile (H2 2.3 in memory, in-process cache), 50,000 seeded applications plus the demo data (50,143 in total), with the client on the same machine.
