package org.jobsite.identityaccess.infrastructure.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.jobsite.identityaccess.infrastructure.messaging.AccessLogRetentionScheduler;
import org.jobsite.identityaccess.infrastructure.persistence.AccessLogPartitionMaintainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;

@ExtendWith(OutputCaptureExtension.class)
class AccessLogRetentionIT extends InfrastructureIntegrationTest {

  private static final String RETENTION = "identity-access.access-log-retention-days";

  @Autowired private AccessLogRetentionScheduler scheduler;
  @Autowired private AccessLogPartitionMaintainer maintainer;
  @Autowired private SecuritySettingRepository settings;
  @Autowired private MutableClock clock;
  @Autowired private JdbcClient jdbc;

  @AfterEach
  void restore() {
    clock.set(Instant.now().truncatedTo(ChronoUnit.MILLIS));
    settings.upsert(RETENTION, "365", clock.instant(), null);
    maintainer.ensurePartitions();
  }

  @Test
  @DisplayName(
      "P3-BC01-B2 the daily job creates partitions ahead and drops only months wholly older than the (#39-updated) retention; DEFAULT stays")
  void createsAheadAndDropsExpired() {
    clock.set(Instant.parse("2040-06-15T00:00:00Z"));
    settings.upsert(RETENTION, "30", clock.instant(), null);
    partition("2040-04-01", "2040-05-01", "204004");
    partition("2040-05-01", "2040-06-01", "204005");

    assertThat(scheduler.run())
        .contains("access_log_entry_204004")
        .doesNotContain("access_log_entry_204005");

    assertThat(maintainer.monthlyPartitions())
        .contains(
            "access_log_entry_204005",
            "access_log_entry_204006",
            "access_log_entry_204007",
            "access_log_entry_204008")
        .doesNotContain("access_log_entry_204004");
    assertThat(exists("access_log_entry_default")).isTrue();

    clock.advance(Duration.ofDays(31)); // 2040-07-16: cutoff 2040-06-16 covers May wholly
    assertThat(scheduler.run()).contains("access_log_entry_204005");
    assertThat(maintainer.monthlyPartitions()).contains("access_log_entry_204009");
    assertThat(exists("access_log_entry_default")).isTrue();
  }

  @Test
  @DisplayName(
      "P3-BC01-B2 a month whose rows sit in DEFAULT cannot be created: logged at ERROR, DEFAULT rows at WARN, the run goes on")
  void failuresAreLogged(CapturedOutput output) {
    jdbc.sql(
            "INSERT INTO identity_access.access_log_entry (entry_id, occurred_at, event_type,"
                + " outcome) VALUES (:id, '2041-03-10T00:00:00Z'::timestamptz, 'LOGIN_FAILED',"
                + " 'FAILURE')")
        .param("id", UUID.randomUUID())
        .update();
    clock.set(Instant.parse("2041-02-01T00:00:00Z"));

    assertThat(maintainer.ensurePartitions()).isEqualTo(1);
    assertThat(maintainer.defaultPartitionRows()).isPositive();
    scheduler.run();

    assertThat(output.getOut() + output.getErr())
        .contains("ERROR")
        .contains("access_log_entry_204103 could not be created")
        .contains("WARN")
        .contains("access log rows sit in the DEFAULT partition");
    assertThat(maintainer.monthlyPartitions())
        .contains("access_log_entry_204102", "access_log_entry_204104")
        .doesNotContain("access_log_entry_204103");
  }

  private void partition(String from, String to, String suffix) {
    jdbc.sql(
            "CREATE TABLE IF NOT EXISTS identity_access.access_log_entry_"
                + suffix
                + " PARTITION OF identity_access.access_log_entry FOR VALUES FROM ('"
                + from
                + " 00:00:00+00') TO ('"
                + to
                + " 00:00:00+00')")
        .update();
  }

  private boolean exists(String name) {
    return Boolean.TRUE.equals(
        jdbc.sql(
                "SELECT EXISTS (SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid ="
                    + " c.relnamespace WHERE n.nspname = 'identity_access' AND c.relname = :n)")
            .param("n", name)
            .query(Boolean.class)
            .single());
  }
}
