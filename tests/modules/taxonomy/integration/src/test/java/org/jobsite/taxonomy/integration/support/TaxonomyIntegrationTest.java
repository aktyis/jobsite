package org.jobsite.taxonomy.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.PublishTaxonomyReleaseCommand;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base of every BC-02 integration test (Foundations §10.5): one shared application context ({@link
 * TaxonomyTestApplication}, profile {@code it}, stub security, Flyway per module schema on the
 * singleton PostgreSQL container), MockMvc with the real security filter chain.
 *
 * <p>Isolation: tests that need a known state call {@link #resetToBaseline()}, which removes
 * everything but the migration-created baseline release 1 and its reference items. Outbox rows are
 * never deleted; tests read the outbox above a high-water mark ({@link #outboxHighWater()}).
 */
@SpringBootTest(
    classes = TaxonomyTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "spring.servlet.multipart.max-file-size=8MB",
      "spring.servlet.multipart.max-request-size=9MB",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-02")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
public abstract class TaxonomyIntegrationTest {

  /** ADMIN with MFA on {@link TestActors#ADMIN_ACCOUNT}. */
  protected static final Actor ADMIN = TestActors.admin(true);

  /** Stub-security header value of {@link #ADMIN} (Foundations §8.2). */
  protected static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";

  protected static final String STUB_HEADER = "X-Stub-User";

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commandBus;
  @Autowired protected TaxonomyReader reader;
  @Autowired protected TaxonomyAdministration administration;
  @Autowired protected MockMvc mvc;
  @Autowired protected PlatformTransactionManager transactions;

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(25));
  }

  // ---------------------------------------------------------------- state

  /**
   * Back to "fresh installation": deletes every row that is not part of baseline release 1 (V5
   * seed). The release-immutability trigger is bypassed for this session only.
   */
  protected void resetToBaseline() {
    new TransactionTemplate(transactions)
        .executeWithoutResult(s -> {
          jdbc.sql("SET LOCAL session_replication_role = replica").update();
          for (String sql :
              List.of(
                  "DELETE FROM taxonomy.proposed_change",
                  "DELETE FROM taxonomy.taxonomy_change_set",
                  "DELETE FROM taxonomy.taxonomy_release_change WHERE version > 1",
                  "DELETE FROM taxonomy.taxonomy_release WHERE version > 1",
                  "DELETE FROM taxonomy.skill_synonym",
                  "DELETE FROM taxonomy.skill",
                  "DELETE FROM taxonomy.occupation",
                  "DELETE FROM taxonomy.training_program",
                  "DELETE FROM taxonomy.reference_list_item WHERE introduced_in_version > 1")) {
            jdbc.sql(sql).update();
          }
        });
  }

  protected long outboxHighWater() {
    return jdbc.sql("SELECT coalesce(max(position), 0) FROM taxonomy.outbox")
        .query(Long.class)
        .single();
  }

  /** TaxonomyUpdated outbox rows above the high-water mark, in position order. */
  protected List<Map<String, Object>> taxonomyUpdatedSince(long highWater) {
    return jdbc.sql(
            "SELECT position, event_type, event_version, aggregate_type, aggregate_id, status,"
                + " payload::text AS payload,"
                + " (payload ->> 'taxonomyVersion')::bigint AS taxonomy_version,"
                + " jsonb_typeof(payload -> 'taxonomyVersion') AS version_json_type"
                + " FROM taxonomy.outbox WHERE position > :p AND event_type = 'TaxonomyUpdated'"
                + " ORDER BY position")
        .param("p", highWater)
        .query()
        .listOfRows();
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  // ---------------------------------------------------------------- commands

  protected Result<ProposedChangeId> proposeSkill(
      String code, String labelAr, String labelEn, TermView... synonyms) {
    return commandBus.send(
        new ProposeAddSkillCommand(
            code, labelAr, labelEn, SkillType.HARD, List.of(synonyms), null, ADMIN));
  }

  protected ProposedChangeId givenProposedSkill(
      String code, String labelAr, String labelEn, TermView... synonyms) {
    Result<ProposedChangeId> r = proposeSkill(code, labelAr, labelEn, synonyms);
    assertThat(r.isSuccess()).as("seed: propose %s -> %s", code, describe(r)).isTrue();
    return r.value();
  }

  protected Result<TaxonomyVersion> publish() {
    return commandBus.send(new PublishTaxonomyReleaseCommand(ADMIN));
  }

  protected TaxonomyVersion givenPublished() {
    Result<TaxonomyVersion> r = publish();
    assertThat(r.isSuccess()).as("seed: publish -> %s", describe(r)).isTrue();
    return r.value();
  }

  protected TaxonomyVersion givenReleaseWithSkill(String code) {
    givenProposedSkill(code, "مهارة " + code, "Skill " + code);
    return givenPublished();
  }

  protected static TermView en(String term) {
    return new TermView(Language.EN, term);
  }

  protected static TermView ar(String term) {
    return new TermView(Language.AR, term);
  }

  protected static String describe(Result<?> r) {
    return r.isSuccess() ? "Success(" + r.value() + ")" : "Failure(" + r.error().code() + ")";
  }

  protected static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected Failure(%s) but was %s", code, describe(r)).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }
}
