package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.model.EntryOrigin;
import org.jobsite.matching.domain.model.GenerationStamp;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistEntry;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Shortlists by job: header row, entries and manual-removal marks; saves are optimistic. */
public final class JdbcShortlistRepository implements ShortlistRepository {

  private static final String HEADER =
      "SELECT job_posting_id, employer_id, active_view, generated_policy_version, generated_at,"
          + " version FROM "
          + T
          + "shortlist";

  private final JdbcClient jdbc;

  public JdbcShortlistRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<Shortlist> findById(JobPostingId job) {
    return jdbc.sql(HEADER + " WHERE job_posting_id = :j")
        .param("j", job.value())
        .query((rs, n) -> header(rs))
        .optional()
        .map(this::load);
  }

  @Override
  public List<Shortlist> findContaining(JobSeekerId seeker) {
    return jdbc
        .sql(
            HEADER
                + " WHERE job_posting_id IN (SELECT job_posting_id FROM "
                + T
                + "shortlist_entry WHERE job_seeker_id = :s UNION SELECT job_posting_id FROM "
                + T
                + "shortlist_removed_seeker WHERE job_seeker_id = :s) ORDER BY job_posting_id")
        .param("s", seeker.value())
        .query((rs, n) -> header(rs))
        .list()
        .stream()
        .map(this::load)
        .toList();
  }

  @Override
  public Optional<Shortlist> findFirstContaining(JobSeekerId seeker) {
    return jdbc.sql(
            HEADER
                + " WHERE job_posting_id IN (SELECT job_posting_id FROM "
                + T
                + "shortlist_entry WHERE job_seeker_id = :s) ORDER BY job_posting_id LIMIT 1")
        .param("s", seeker.value())
        .query((rs, n) -> header(rs))
        .optional()
        .map(this::load);
  }

  @Override
  public List<Shortlist> findByEmployer(EmployerId employer) {
    return jdbc
        .sql(HEADER + " WHERE employer_id = :e ORDER BY job_posting_id")
        .param("e", employer.value())
        .query((rs, n) -> header(rs))
        .list()
        .stream()
        .map(this::load)
        .toList();
  }

  @Override
  public void save(Shortlist s) {
    GenerationStamp stamp = s.generatedWith();
    int changed =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "shortlist AS t (job_posting_id, employer_id, active_view,"
                    + " generated_policy_version, generated_at, version) VALUES (:j, :e, :view,"
                    + " :pv, :at, :expected) ON CONFLICT (job_posting_id) DO UPDATE SET"
                    + " employer_id = EXCLUDED.employer_id, active_view = EXCLUDED.active_view,"
                    + " generated_policy_version = EXCLUDED.generated_policy_version,"
                    + " generated_at = EXCLUDED.generated_at, version = t.version + 1"
                    + " WHERE t.version = :expected")
            .param("j", s.id().value())
            .param("e", s.employerId().value())
            .param("view", s.activeView())
            .param(
                "pv", stamp == null ? null : stamp.policyVersion().value(), java.sql.Types.INTEGER)
            .param("at", stamp == null ? null : Sql.ts(stamp.generatedAt()), java.sql.Types.OTHER)
            .param("expected", s.version())
            .update();
    if (changed == 0) {
      throw new OptimisticLockingFailureException(
          "shortlist " + s.id().value() + " changed concurrently");
    }
    jdbc.sql("DELETE FROM " + T + "shortlist_entry WHERE job_posting_id = :j")
        .param("j", s.id().value())
        .update();
    jdbc.sql("DELETE FROM " + T + "shortlist_removed_seeker WHERE job_posting_id = :j")
        .param("j", s.id().value())
        .update();
    int order = 0;
    for (ShortlistEntry e : s.entries()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "shortlist_entry (job_posting_id, job_seeker_id, origin, rank_at_generation,"
                  + " sort_order, added_at, added_by) VALUES (:j, :s, :origin, :rank, :ord,"
                  + " :at, :by)")
          .param("j", s.id().value())
          .param("s", e.jobSeekerId().value())
          .param("origin", e.origin().name())
          .param("rank", e.rankAtGeneration(), java.sql.Types.INTEGER)
          .param("ord", order++)
          .param("at", Sql.ts(e.addedAt()))
          .param("by", e.addedBy() == null ? null : e.addedBy().value(), java.sql.Types.OTHER)
          .update();
    }
    for (JobSeekerId removed : s.manuallyRemoved()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "shortlist_removed_seeker (job_posting_id, job_seeker_id, removed_at)"
                  + " VALUES (:j, :s, :at)")
          .param("j", s.id().value())
          .param("s", removed.value())
          .param("at", Sql.ts(stamp == null ? java.time.Instant.EPOCH : stamp.generatedAt()))
          .update();
    }
  }

  private record Header(
      UUID job, UUID employer, boolean activeView, Integer policy, java.time.Instant at, long v) {}

  private static Header header(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new Header(
        Sql.uuid(rs, "job_posting_id"),
        Sql.uuid(rs, "employer_id"),
        rs.getBoolean("active_view"),
        Sql.intOrNull(rs, "generated_policy_version"),
        Sql.instant(rs, "generated_at"),
        rs.getLong("version"));
  }

  private Shortlist load(Header h) {
    List<ShortlistEntry> entries =
        new ArrayList<>(
            jdbc.sql(
                    "SELECT job_seeker_id, origin, rank_at_generation, added_at, added_by FROM "
                        + T
                        + "shortlist_entry WHERE job_posting_id = :j ORDER BY sort_order")
                .param("j", h.job())
                .query((rs, n) -> {
                  UUID by = Sql.uuid(rs, "added_by");
                  return new ShortlistEntry(
                      new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
                      EntryOrigin.valueOf(rs.getString("origin")),
                      Sql.intOrNull(rs, "rank_at_generation"),
                      Sql.instant(rs, "added_at"),
                      by == null ? null : new UserAccountId(by));
                })
                .list());
    Set<JobSeekerId> removed = new LinkedHashSet<>();
    jdbc.sql(
            "SELECT job_seeker_id FROM "
                + T
                + "shortlist_removed_seeker WHERE job_posting_id = :j ORDER BY job_seeker_id")
        .param("j", h.job())
        .query((rs, n) -> removed.add(new JobSeekerId(Sql.uuid(rs, "job_seeker_id"))))
        .list();
    GenerationStamp stamp =
        h.policy() == null
            ? null
            : new GenerationStamp(new PolicyVersionNumber(h.policy()), h.at());
    return Shortlist.restore(
        new JobPostingId(h.job()),
        new EmployerId(h.employer()),
        entries,
        removed,
        stamp,
        h.activeView(),
        h.v());
  }
}
