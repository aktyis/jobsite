package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.application.command.PublishTaxonomyReleaseCommand;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Slice S3 — the publish transaction (§14.1; named multi-aggregate transaction G-XQ-19; K-41 outbox
 * in the same transaction; INV-08, 09, 11, 13; AC-05, 06, 07, 11).
 */
class PublishTransactionIT extends TaxonomyIntegrationTest {

  @Autowired DataSource dataSource;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private UUID openChangeSetId() {
    ChangeSetView view = administration.currentChangeSet().value();
    return view.changeSetId();
  }

  @Test
  @DisplayName(
      "T-BC02-I02 AC-BC02-05 AC-BC02-07 publish commits items, taxonomy_release, taxonomy_release_change, change set status and the outbox row together")
  void publishCommitsEverything() {
    givenProposedSkill("I02-A", "لحام", "Welding", en("arc welding"));
    givenProposedSkill("I02-B", "نجارة", "Carpentry");
    UUID changeSet = openChangeSetId();
    long highWater = outboxHighWater();

    TaxonomyVersion version = givenPublished();

    assertThat(version).isEqualTo(new TaxonomyVersion(2));
    Map<String, Object> release =
        jdbc.sql(
                "SELECT published_by, change_set_id FROM taxonomy.taxonomy_release WHERE version = 2")
            .query()
            .singleRow();
    assertThat(release.get("published_by")).isEqualTo(ADMIN.userAccountId().value());
    assertThat(release.get("change_set_id")).isEqualTo(changeSet);
    assertThat(
            jdbc.sql(
                    "SELECT item_type || ':' || item_code || ':' || change_type"
                        + " FROM taxonomy.taxonomy_release_change WHERE version = 2 ORDER BY seq")
                .query(String.class)
                .list())
        .containsExactly("SKILL:I02-A:ADDED", "SKILL:I02-B:ADDED");
    Map<String, Object> cs =
        jdbc.sql(
                "SELECT status, published_version, published_at FROM taxonomy.taxonomy_change_set"
                    + " WHERE change_set_id = :id")
            .param("id", changeSet)
            .query()
            .singleRow();
    assertThat(cs.get("status")).isEqualTo("PUBLISHED");
    assertThat(((Number) cs.get("published_version")).longValue()).isEqualTo(2L);
    assertThat(cs.get("published_at")).isNotNull();
    assertThat(
            jdbc.sql(
                    "SELECT last_changed_in_version FROM taxonomy.skill WHERE skill_code = 'I02-A'")
                .query(Long.class)
                .single())
        .isEqualTo(2L);
    assertThat(
            count(
                "SELECT count(*) FROM taxonomy.skill_synonym WHERE skill_code = 'I02-A' AND active"))
        .isOne();
    assertThat(taxonomyUpdatedSince(highWater))
        .singleElement()
        .satisfies(row -> {
          assertThat(row.get("event_version")).isEqualTo(1);
          assertThat(row.get("aggregate_type")).isEqualTo("TaxonomyRelease");
          assertThat(row.get("aggregate_id")).isEqualTo("taxonomy");
          assertThat(row.get("taxonomy_version")).isEqualTo(2L);
        });
    assertThat(reader.findSkill(new SkillCode("I02-A"))).isPresent();
  }

  @Test
  @DisplayName(
      "T-BC02-I02 AC-BC02-05 INV-BC02-11 an injected failure (exception or Failure) while writing the outbox rolls back the release, the items and the change set")
  void injectedFailureRollsBackAll() {
    givenProposedSkill("I02-X", "لحام", "Welding");
    UUID changeSet = openChangeSetId();
    long highWater = outboxHighWater();
    jdbc.sql(
            "CREATE OR REPLACE FUNCTION taxonomy.i02_fail() RETURNS trigger LANGUAGE plpgsql AS"
                + " $$ BEGIN RAISE EXCEPTION 'T-BC02-I02 injected failure'; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER i02_fail BEFORE INSERT ON taxonomy.outbox"
                + " FOR EACH ROW EXECUTE FUNCTION taxonomy.i02_fail()")
        .update();
    try {
      // An infrastructure fault may surface as an exception or as a Failure; what counts is that
      // nothing of the publish was committed (asserted below).
      Result<TaxonomyVersion> outcome;
      try {
        outcome = commandBus.send(new PublishTaxonomyReleaseCommand(ADMIN));
      } catch (RuntimeException expected) {
        outcome = null;
      }
      assertThat(outcome == null || outcome.isFailure())
          .as("publish must not succeed while the outbox insert fails: %s", outcome)
          .isTrue();
    } finally {
      jdbc.sql("DROP TRIGGER IF EXISTS i02_fail ON taxonomy.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS taxonomy.i02_fail()").update();
    }

    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release WHERE version > 1")).isZero();
    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release_change WHERE version > 1"))
        .isZero();
    assertThat(count("SELECT count(*) FROM taxonomy.skill WHERE skill_code = 'I02-X'")).isZero();
    assertThat(
            jdbc.sql("SELECT status FROM taxonomy.taxonomy_change_set WHERE change_set_id = :id")
                .param("id", changeSet)
                .query(String.class)
                .single())
        .isEqualTo("OPEN");
    assertThat(taxonomyUpdatedSince(highWater)).isEmpty();
    assertThat(reader.currentVersion()).isEqualTo(new TaxonomyVersion(1));

    assertThat(givenPublished())
        .as("the same change set publishes once the fault is gone")
        .isEqualTo(new TaxonomyVersion(2));
  }

  @Test
  @DisplayName(
      "AC-BC02-11 INV-BC02-03 a synonym that became ACTIVE elsewhere after proposing is rejected at publish (TAXONOMY_SYNONYM_CONFLICT) and nothing is written")
  void synonymRecheckedAtPublish() {
    givenProposedSkill("I02-OTHER", "جداول", "Tables", en("tabulator"));
    givenPublished();
    givenProposedSkill("I02-S", "إكسل", "Spreadsheets", en("excel"));
    long highWater = outboxHighWater();
    // out-of-band change after the propose-time check: I02-OTHER now owns "excel" as well
    assertThat(
            jdbc.sql(
                    "UPDATE taxonomy.skill_synonym SET term = 'excel', normalized_term = 'excel'"
                        + " WHERE skill_code = 'I02-OTHER'")
                .update())
        .isOne();

    Result<TaxonomyVersion> result = publish();

    assertFailure(result, "TAXONOMY_SYNONYM_CONFLICT");
    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release WHERE version > 2")).isZero();
    assertThat(count("SELECT count(*) FROM taxonomy.skill WHERE skill_code = 'I02-S'")).isZero();
    assertThat(taxonomyUpdatedSince(highWater)).isEmpty();
    assertThat(administration.currentChangeSet().value().proposals()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC02-I03 AC-BC02-06 two concurrent PublishTaxonomyRelease: one succeeds, the other fails TAXONOMY_CONCURRENT_PUBLISH; versions stay contiguous")
  void concurrentPublish() throws Exception {
    givenProposedSkill("I03-A", "لحام", "Welding");
    long highWater = outboxHighWater();
    List<Result<TaxonomyVersion>> results = new ArrayList<>();
    ExecutorService pool = Executors.newFixedThreadPool(2);
    // Hold back every INSERT into taxonomy_release (reads stay possible) so both publishers have
    // read the OPEN change set before either can commit; then release the lock.
    try (Connection blocker = dataSource.getConnection()) {
      blocker.setAutoCommit(false);
      try (Statement st = blocker.createStatement()) {
        st.execute("LOCK TABLE taxonomy.taxonomy_release IN EXCLUSIVE MODE");
      }
      Callable<Result<TaxonomyVersion>> publisher =
          () -> commandBus.send(new PublishTaxonomyReleaseCommand(ADMIN));
      Future<Result<TaxonomyVersion>> first = pool.submit(publisher);
      Future<Result<TaxonomyVersion>> second = pool.submit(publisher);
      try {
        await(Duration.ofSeconds(10))
            .until(() ->
                count(
                        "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                            + " AND datname = current_database()")
                    >= 2);
      } catch (org.awaitility.core.ConditionTimeoutException e) {
        // the implementation serialised earlier (e.g. lock on the change set); still a valid race
      }
      blocker.rollback();
      results.add(first.get(30, TimeUnit.SECONDS));
      results.add(second.get(30, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }

    assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
    assertThat(results)
        .filteredOn(Result::isFailure)
        .singleElement()
        .satisfies(r -> assertThat(r.error().code()).isEqualTo("TAXONOMY_CONCURRENT_PUBLISH"));
    assertThat(
            jdbc.sql("SELECT version FROM taxonomy.taxonomy_release ORDER BY version")
                .query(Long.class)
                .list())
        .containsExactly(1L, 2L);
    assertThat(taxonomyUpdatedSince(highWater)).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC02-06 consecutive publishes yield contiguous versions 2, 3, 4 with one #36 each")
  void contiguousVersions() {
    long highWater = outboxHighWater();

    givenReleaseWithSkill("I03-V2");
    givenReleaseWithSkill("I03-V3");
    givenReleaseWithSkill("I03-V4");

    assertThat(
            jdbc.sql("SELECT version FROM taxonomy.taxonomy_release ORDER BY version")
                .query(Long.class)
                .list())
        .containsExactly(1L, 2L, 3L, 4L);
    assertThat(taxonomyUpdatedSince(highWater))
        .extracting(r -> r.get("taxonomy_version"))
        .containsExactly(2L, 3L, 4L);
  }

  @Test
  @DisplayName(
      "T-BC02-A03 AC-BC02-06 an empty publish fails TAXONOMY_CHANGE_SET_EMPTY and writes no outbox row")
  void emptyPublishWritesNothing() {
    long highWater = outboxHighWater();

    assertFailure(publish(), "TAXONOMY_CHANGE_SET_EMPTY");

    assertThat(taxonomyUpdatedSince(highWater)).isEmpty();
    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release")).isOne();
  }

  @Test
  @DisplayName(
      "T-BC02-A10 AC-BC02-05 the TaxonomyAdministration bean publishes with publishedBy = the admin's user account")
  void administrationBean() {
    givenProposedSkill("I02-ADM", "إدارة", "Administration");
    UUID admin = UUID.fromString("00000000-0000-4000-a000-00000000b014");

    var result =
        administration.publishRelease(new org.jobsite.buildingblocks.sharedkernel.AdminId(admin));

    assertThat(result.isSuccess()).as(describe(result)).isTrue();
    assertThat(
            jdbc.sql("SELECT published_by FROM taxonomy.taxonomy_release WHERE version = :v")
                .param("v", result.value().value())
                .query(UUID.class)
                .single())
        .isEqualTo(admin);
  }
}
