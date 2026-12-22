package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.model.BehaviorWeight;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Behavior signals per seeker and job (kept only while the consent is given). */
public final class JdbcBehaviorProfileRepository implements BehaviorProfileRepository {

  /** The most neighbours the collaborative score looks at. */
  static final int MAX_NEIGHBOURS = 500;

  private final JdbcClient jdbc;

  public JdbcBehaviorProfileRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<BehaviorProfile> findBySeeker(JobSeekerId seeker) {
    Map<JobPostingId, BehaviorWeight> signals = new LinkedHashMap<>();
    jdbc.sql(
            "SELECT job_posting_id, total_weight, signal_count, last_signal_at FROM "
                + T
                + "behavior_signal WHERE job_seeker_id = :s ORDER BY job_posting_id")
        .param("s", seeker.value())
        .query((rs, n) -> {
          signals.put(
              new JobPostingId(Sql.uuid(rs, "job_posting_id")),
              new BehaviorWeight(
                  rs.getBigDecimal("total_weight"),
                  rs.getInt("signal_count"),
                  Sql.instant(rs, "last_signal_at")));
          return null;
        })
        .list();
    return signals.isEmpty() ? Optional.empty() : Optional.of(new BehaviorProfile(seeker, signals));
  }

  @Override
  public void save(BehaviorProfile profile) {
    jdbc.sql("DELETE FROM " + T + "behavior_signal WHERE job_seeker_id = :s")
        .param("s", profile.jobSeekerId().value())
        .update();
    for (Map.Entry<JobPostingId, BehaviorWeight> e : profile.signals().entrySet()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "behavior_signal (job_seeker_id, job_posting_id, total_weight, signal_count,"
                  + " last_signal_at) VALUES (:s, :j, :w, :c, :at)")
          .param("s", profile.jobSeekerId().value())
          .param("j", e.getKey().value())
          .param("w", e.getValue().totalWeight())
          .param("c", e.getValue().count())
          .param("at", Sql.ts(e.getValue().lastSignalAt()))
          .update();
    }
  }

  @Override
  public List<BehaviorProfile> findNeighbours(JobSeekerId self, Set<JobPostingId> engagedJobs) {
    if (engagedJobs.isEmpty()) {
      return List.of();
    }
    List<UUID> jobs = engagedJobs.stream().map(JobPostingId::value).toList();
    List<UUID> neighbours =
        jdbc.sql(
                "SELECT DISTINCT bs.job_seeker_id FROM "
                    + T
                    + "behavior_signal bs JOIN "
                    + T
                    + "seeker_matching_view v ON v.job_seeker_id = bs.job_seeker_id WHERE"
                    + " v.behavior_consent AND bs.job_posting_id IN (:jobs) AND bs.job_seeker_id <>"
                    + " :self ORDER BY bs.job_seeker_id LIMIT :max")
            .param("jobs", jobs)
            .param("self", self.value())
            .param("max", MAX_NEIGHBOURS)
            .query(UUID.class)
            .list();
    if (neighbours.isEmpty()) {
      return List.of();
    }
    Map<UUID, Map<JobPostingId, BehaviorWeight>> byNeighbour = new HashMap<>();
    jdbc.sql(
            "SELECT job_seeker_id, job_posting_id, total_weight, signal_count, last_signal_at FROM "
                + T
                + "behavior_signal WHERE job_seeker_id IN (:ids)")
        .param("ids", neighbours)
        .query((rs, n) -> {
          byNeighbour
              .computeIfAbsent(Sql.uuid(rs, "job_seeker_id"), k -> new LinkedHashMap<>())
              .put(
                  new JobPostingId(Sql.uuid(rs, "job_posting_id")),
                  new BehaviorWeight(
                      rs.getBigDecimal("total_weight") == null
                          ? BigDecimal.ZERO
                          : rs.getBigDecimal("total_weight"),
                      rs.getInt("signal_count"),
                      Sql.instant(rs, "last_signal_at")));
          return null;
        })
        .list();
    List<BehaviorProfile> out = new ArrayList<>();
    for (UUID id : neighbours) {
      out.add(new BehaviorProfile(new JobSeekerId(id), byNeighbour.get(id)));
    }
    return out;
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "behavior_signal WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .update();
  }
}
