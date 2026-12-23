# Wave 6b system audit: BC-12 integration (P3-W6b-UNLOCK)

Scope: branch build/w6b-integration, d776215 + f2b55a6 vs 097f73a. Static audit by diff and code reading.
The auditor did not re-run the Docker suites; the green system run is the integration engineer's claim.

## Verdict: APPROVE (0 BLOCKING, 3 SHOULD, 5 NIT)

## 1. Locked tests unedited
`git diff --name-status 097f73a HEAD` touches under tests/system only: WaveSixDiscoverySystemTest (new),
SystemTestConfiguration, UpstreamStandIns, V1__system_test_bc12_stand_in.sql (deleted). So
AccountDeletionCompensationSystemTest, AccountDeletionFanOutSystemTest, T-SYS-10, HostBootSystemTest and
WaveFour/Five systests are byte-identical to main. Their assertions are untouched.

purgeHandler now throws for any module except APPLICATION_TRACKING (real) and JOB_DISCOVERY (real). Every caller
in tests/system is AccountDeletionCompensationSystemTest lines 111 and 161, both with APPLICATION_TRACKING. FanOut
and the others do not call it. PurgeFaults is armed only for PurgeContext.APP (Compensation 105/160/187). The
throw therefore cannot be reached by any locked test. The reasoning holds, not only the green run.
JOB_SUSPENDED_HANDLER now points at the real job-discovery.OnJobSuspended, so T-SYS-63 asserts the same inbox row
and status against a real consumer.
Residual: PurgeFaults still has unused contexts (JD, MR, CVA, ACT, DLS), harmless. See NIT-3.

## 2. SystemTestConfiguration edit (not on the approved list): SCOPE EXTENSION, benign
Change: `@ImportTestcontainers({Postgres, OpenSearch})` plus javadoc. Without it nothing registers
`jobsite.opensearch.url` and the host would hit localhost:9200. The unlock text says "OpenSearch test container in
tests/system", so this is the only place that can live. The file holds no assertions; no existing behaviour changes.
Recommendation to the human: ratify, record as covered by the P3-W6b-UNLOCK wording. Not a violation.

## 3. WaveSixDiscoverySystemTest T-SYS-89..92
Good:
- Real projection into the real index: the host runs the real BC-07 to BC-12 flow (#22/#25/#28) and the tests read
  it back through GET /job-listings. No stand-in remains.
- Real auth: seekerHeader/adminHeader and the stub filter chain. Guest toggle gives 401. Guest events use the
  X-Guest-Session-Id header.
- Awaitility via `await(...)` (50 ms poll). Pre-existing helper.
- Frozen clock: clock.advance(5s) between pause, resume, suspend and reinstate gives strictly ordered occurredAt for
  the projection. Deliberate. The 61 min advance in T-SYS-92 only runs after JD acks, as in the existing
  deletion tests.
- Unique token per test and exact-set assertions (`containsExactlyInAnyOrder`) make parallel data harmless.
- T-SYS-91 refreshes the percolator index (`_refresh` inside openSearchCount) before the matching job is
  published, so there is no race on percolator visibility. It also checks no back-fill.
- T-SYS-92: percolator docs are counted straight from OpenSearch (`saved_search_queries`, `_count` with an owner
  term, after `_refresh`): seeker 1 then 0, control 1 unchanged. The tombstone, one #46(JD) per seeker (outbox
  hasSize(1), including a seeker with no JD data) and control isolation in 5 tables are asserted. The 7 acks are
  `containsExactlyInAnyOrder(CVA, MR, JD, ACT, APP, DLS, IAM)`. Every purger is real by construction, because no
  stand-in purger is left and purgeHandler throws.

SHOULD-1 (T-SYS-91, negatives): `assertThat(alerts(seekerId)).hasSize(1)` right after the non-matching "Unrelated
Painter" job has no wait. A late alert would pass vacuously. The later `alerts.get(1)` contains `again` and size 2
after resume does prove the Painter and suspended jobs never alerted, so the end state is covered. Fix at the next
unlock: wait on the Painter's own projection (searchIds contains it) before the negative check.
SHOULD-2 (T-SYS-92, "7 of 7 from real consumers"): evidence is the ack context set only. Add, at the next unlock,
an inbox check that each purger's handler row for the #8 is PROCESSED under its real handler name
(job-discovery.OnAccountDeletionRequested and the others). That makes the claim observable, not structural.

NIT-1: `assertThat(alertJob).isNotNull()` (T-SYS-92) and `assertThat(alertEvent).isNotNull()` (T-SYS-91) are
tautologies (`single()` already asserts). Drop them.
NIT-2: pauseForIndexing() is Thread.sleep(2500), the one sleep in the class. It is a negative-window wait and
tolerable, but a positive follow-up job (as above) would replace it.
NIT-3: T-SYS-90 asserts `matchPercentage` isNumber and `added.getBody()).contains("true")`. Weak. Comparing the
percentage with matching.match.score would prove the real BC-11 link.

## 4. Host wiring
- JobSiteApplication @Import of JobDiscoveryModuleConfiguration and JobDiscoveryApiConfiguration follows the
  pattern of the other modules.
- yml keys match JobDiscoveryProperties (@ConfigurationProperties("jobsite.job-discovery")): search.top-n and
  max-page-size, filter-cache.ttl, alerts.max-per-job, matching.timeout, query-understanding.timeout,
  opensearch.init-fatal, request-timeout, search-timeout, index-reconciler.enabled and interval. Relaxed binding
  covers kebab-case. The defaults repeat the record defaults.
- jobsite.opensearch.url/username/password/api-key/truststore.* match the @Value keys in
  JobDiscoveryModuleConfiguration (lines 105 to 110). Credentials use ${ENV:} with empty defaults, no secrets in
  the repo. docker and local profiles already set the url.
- application-it.yml: reconciler off, 2 s budgets for matching and query-understanding in tests. This is
  legitimate (cold JVM) and T-SYS-90 asserts matchDegraded=false, so it is not masking degradation.
- 00-flyway.sh adds the job_discovery schema. The 99 smoke script is executable (100755), cleans its data per run,
  uses `python3 -I`, polls instead of sleeping blindly, and checks no REJECTED/FAILED/DEAD inbox rows.
- docker-compose.yml is unchanged: OpenSearch already exists and `app` already depends_on it healthy.
  Foundations section 7.5 lists OpenSearch as a required health component.
NIT-4: the comment cites "arch review 4.2" and the Hikari budget; I did not re-derive the pool budget.

## 5. OpenSearch-down finding
Observed: the host starts (non-fatal initializer), but /actuator/health is 503 because OpenSearchHealthIndicator is
DOWN, so the compose healthcheck (aggregate /actuator/health) marks `app` unhealthy.
Judgement: this is specified behaviour, not a defect. Foundations section 7.5 says the aggregate returns 200 only
when db, opensearch and messaging are up, and the indicator's own javadoc says it is not part of liveness and does
not block readiness. Moving it out of the aggregate would contradict section 7.5 and hide a real degradation (search,
listing and the purge of seekers with saved searches depend on it). The probes groups already isolate liveness and
readiness, so orchestrators are not affected.
Recommendation: KEEP it in the aggregate. Note: `app` has no dependants and no restart policy, so "unhealthy" only
reports. SHOULD-3: add one sentence to the Foundations ops notes (or the compose comment) that a 503 aggregate with
a live host means a dependency is down, and that production probes must use /actuator/health/liveness and
/readiness (management port 8081, section 7.4). Optionally switch the compose healthcheck to /readiness only if the
team wants the container to stay healthy through an OpenSearch outage. Do not use liveness for that; it would never
fail.

## 6. Stand-ins and dead code
- PublishAsActivityTracking is NOT dead: WaveFiveSystemTest line 438 still uses it for the late #37 to a purged
  seeker (its javadoc says so). The handler set activityTrackingTestPublisherHandlers must stay. Only the
  job-bound-#37 use (DEF-W5-01) is closed.
- PublishAsMatching is used by WaveFour (2x) and AccountDeletionCompensation (1x, out-of-order ack). It stays,
  with matchingTestPublisherHandlers.
- Dead and gone: jobDiscoveryStandInModule/Handlers, purger(), PurgeAndAck, Consume of SystemTestOnJobSuspended,
  the stand-in migration, and the unused imports.
- Stand-ins still alive for wave 7: BC-14 back-office only: backOfficeStandInModule/Handlers, BACK_OFFICE,
  PublishAsBackOffice (#39 SystemSettingChanged), PARTNER_ONBOARDED_HANDLER consumer, and
  V1__system_test_bc14_stand_in.sql (the only remaining stand-in migration). That migration will collide with the
  real BC-14 V1. Plus the real-module test seams (PublishAsMatching, PublishAsActivityTracking, PurgeFaultInjector,
  PurgeFaults), which are not stand-ins and need the wave 7 decision.
NIT-5: stale javadoc in locked files: AccountDeletionCompensationSystemTest ("the five unbuilt purgers as
stand-ins") and WaveFiveSystemTest ("BC-12 is not built"). Comments only; refresh at the next unlock, no action now.

## Summary of requested follow-ups (none blocks the merge)
SHOULD-1, SHOULD-2 for the next unlock of tests/system; SHOULD-3 docs. Scope extension in section 2: human to ratify.
