package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T-BC12-I01: the Flyway migrations of schema {@code job_discovery}. */
class SchemaIT extends JobDiscoveryIntegrationTest {

  @Test
  @DisplayName(
      "T-BC12-I01: schema job_discovery has every table of package 11.1 incl. seeker_alert_state and"
          + " purged_seeker, plus the kernel outbox and inbox")
  void tablesExist() {
    List<String> tables =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema ="
                    + " 'job_discovery'")
            .query(String.class)
            .list();

    assertThat(tables)
        .contains(
            "interested_list",
            "saved_job",
            "saved_search",
            "saved_search_match",
            "seeker_alert_state",
            "purged_seeker",
            "outbox",
            "inbox");
  }

  @Test
  @DisplayName("T-BC12-I01 / R24: no foreign key leaves the schema")
  void noCrossSchemaForeignKey() {
    long crossing =
        count(
            "SELECT count(*) FROM pg_constraint c JOIN pg_class r ON r.oid = c.conrelid JOIN"
                + " pg_namespace rn ON rn.oid = r.relnamespace JOIN pg_class f ON f.oid ="
                + " c.confrelid JOIN pg_namespace fn ON fn.oid = f.relnamespace WHERE c.contype ="
                + " 'f' AND rn.nspname = 'job_discovery' AND fn.nspname <> 'job_discovery'");

    assertThat(crossing).isZero();
  }

  @Test
  @DisplayName("T-BC12-I01: the unique keys and indexes of package 11.1 exist; criteria is jsonb")
  void keysAndIndexes() {
    List<String> indexes =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'job_discovery'")
            .query(String.class)
            .list();

    assertThat(indexes)
        .contains(
            "uq_saved_search_owner_name",
            "ix_saved_search_owner",
            "ix_saved_job_posting",
            "ix_ssm_seeker");
    String type =
        jdbc.sql(
                "SELECT data_type FROM information_schema.columns WHERE table_schema ="
                    + " 'job_discovery' AND table_name = 'saved_search' AND column_name ="
                    + " 'criteria'")
            .query(String.class)
            .single();
    assertThat(type).isEqualTo("jsonb");
  }
}
