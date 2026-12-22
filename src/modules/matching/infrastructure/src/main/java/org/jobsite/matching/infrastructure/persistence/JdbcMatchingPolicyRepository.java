package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.MatchingPolicyId;
import org.jobsite.matching.domain.model.PolicyStatus;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.ShortlistSize;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The platform policy with its versions (the seed row is created by the migration). */
public final class JdbcMatchingPolicyRepository implements MatchingPolicyRepository {

  private static final String PLATFORM = MatchingPolicyId.PLATFORM.name();

  private final JdbcClient jdbc;
  private final MatchingJson json;

  public JdbcMatchingPolicyRepository(JdbcClient jdbc, MatchingJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public MatchingPolicy load() {
    long version =
        jdbc.sql("SELECT version FROM " + T + "matching_policy WHERE id = :id")
            .param("id", PLATFORM)
            .query(Long.class)
            .single();
    List<PolicyVersion> versions =
        jdbc.sql(
                "SELECT number, weights, threshold, shortlist_size, status, changed_by,"
                    + " changed_at, reason, rolled_back_from FROM "
                    + T
                    + "matching_policy_version WHERE policy_id = :id ORDER BY number")
            .param("id", PLATFORM)
            .query((rs, n) -> {
              UUID by = Sql.uuid(rs, "changed_by");
              Integer from = Sql.intOrNull(rs, "rolled_back_from");
              return new PolicyVersion(
                  new PolicyVersionNumber(rs.getInt("number")),
                  json.readWeights(rs.getString("weights")),
                  new MatchThreshold(rs.getInt("threshold")),
                  new ShortlistSize(rs.getInt("shortlist_size")),
                  PolicyStatus.valueOf(rs.getString("status")),
                  by == null ? null : new AdminId(by),
                  Sql.instant(rs, "changed_at"),
                  rs.getString("reason"),
                  from == null ? null : new PolicyVersionNumber(from));
            })
            .list();
    return MatchingPolicy.restore(versions, version);
  }

  @Override
  public void save(MatchingPolicy policy) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "matching_policy SET version = version + 1 WHERE id = :id AND version ="
                    + " :expected")
            .param("id", PLATFORM)
            .param("expected", policy.version())
            .update();
    if (updated == 0) {
      throw new OptimisticLockingFailureException("the matching policy changed concurrently");
    }
    // The partial unique index allows one ACTIVE row: supersede first, then write the rest.
    List<PolicyVersion> ordered = new ArrayList<>(policy.versions());
    ordered.sort(
        java.util.Comparator.comparing((PolicyVersion v) -> v.status() == PolicyStatus.ACTIVE)
            .thenComparingInt(v -> v.number().value()));
    for (PolicyVersion v : ordered) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "matching_policy_version (policy_id, number, weights, threshold,"
                  + " shortlist_size, status, changed_by, changed_at, reason, rolled_back_from)"
                  + " VALUES (:id, :number, CAST(:weights AS jsonb), :threshold, :size, :status,"
                  + " :by, :at, :reason, :from) ON CONFLICT (policy_id, number) DO UPDATE SET"
                  + " status = EXCLUDED.status")
          .param("id", PLATFORM)
          .param("number", v.number().value())
          .param("weights", json.write(v.weights()))
          .param("threshold", v.threshold().value())
          .param("size", v.shortlistSize().value())
          .param("status", v.status().name())
          .param("by", v.changedBy() == null ? null : v.changedBy().value(), java.sql.Types.OTHER)
          .param("at", Sql.ts(v.changedAt()))
          .param("reason", v.reason())
          .param(
              "from",
              v.rolledBackFrom() == null ? null : v.rolledBackFrom().value(),
              java.sql.Types.INTEGER)
          .update();
    }
  }
}
