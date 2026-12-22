package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.WeightedSkill;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The seeker projection with its candidate-search columns (skills, locations, minimums). */
public final class JdbcSeekerMatchingViewRepository implements SeekerMatchingViewRepository {

  private static final String COLUMNS =
      "job_seeker_id, profile, profile_version, preference, preference_revision,"
          + " preference_changed_at, visible_to_employers, active, behavior_consent,"
          + " behavior_consent_changed_at, updated_at";

  private final JdbcClient jdbc;
  private final MatchingJson json;

  public JdbcSeekerMatchingViewRepository(JdbcClient jdbc, MatchingJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Optional<SeekerMatchingView> findById(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM " + T + "seeker_matching_view WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<SeekerMatchingView> findByIds(Collection<JobSeekerId> seekers) {
    if (seekers.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "seeker_matching_view WHERE job_seeker_id IN (:ids) ORDER BY job_seeker_id")
        .param("ids", seekers.stream().map(JobSeekerId::value).toList())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public void save(SeekerMatchingView v) {
    SeekerMatchingProfile p = v.profile();
    jdbc.sql(
            "INSERT INTO "
                + T
                + "seeker_matching_view (job_seeker_id, profile, profile_version, preference,"
                + " preference_revision, preference_changed_at, visible_to_employers, active,"
                + " behavior_consent, behavior_consent_changed_at, education_rank,"
                + " total_experience_years, updated_at) VALUES (:id, CAST(:profile AS jsonb),"
                + " :pv, CAST(:pref AS jsonb), :rev, :prefAt, :visible, :active, :consent,"
                + " :consentAt, :eduRank, :years, :updated) ON CONFLICT (job_seeker_id) DO UPDATE"
                + " SET profile = EXCLUDED.profile, profile_version = EXCLUDED.profile_version,"
                + " preference = EXCLUDED.preference, preference_revision ="
                + " EXCLUDED.preference_revision, preference_changed_at ="
                + " EXCLUDED.preference_changed_at, visible_to_employers ="
                + " EXCLUDED.visible_to_employers, active = EXCLUDED.active, behavior_consent ="
                + " EXCLUDED.behavior_consent, behavior_consent_changed_at ="
                + " EXCLUDED.behavior_consent_changed_at, education_rank = EXCLUDED.education_rank,"
                + " total_experience_years = EXCLUDED.total_experience_years, updated_at ="
                + " EXCLUDED.updated_at")
        .param("id", v.jobSeekerId().value())
        .param("profile", p == null ? null : json.write(p))
        .param("pv", v.profileVersion())
        .param("pref", v.preference() == null ? null : json.write(v.preference()))
        .param("rev", v.preferenceRevision())
        .param("prefAt", Sql.ts(v.preferenceChangedAt()))
        .param("visible", v.visibleToEmployers())
        .param("active", v.active())
        .param("consent", v.behaviorConsent())
        .param("consentAt", Sql.ts(v.consentChangedAt()))
        .param(
            "eduRank", p == null || p.educationLevel() == null ? null : p.educationLevel().rank())
        .param("years", p == null || p.experience() == null ? null : p.experience().totalYears())
        .param("updated", Sql.ts(v.updatedAt()))
        .update();
    jdbc.sql("DELETE FROM " + T + "seeker_matching_skill WHERE job_seeker_id = :id")
        .param("id", v.jobSeekerId().value())
        .update();
    jdbc.sql("DELETE FROM " + T + "seeker_matching_location WHERE job_seeker_id = :id")
        .param("id", v.jobSeekerId().value())
        .update();
    if (p == null) {
      return;
    }
    for (WeightedSkill s : p.skills()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "seeker_matching_skill (job_seeker_id, skill_code) VALUES (:id, :code)"
                  + " ON CONFLICT DO NOTHING")
          .param("id", v.jobSeekerId().value())
          .param("code", s.code().value())
          .update();
    }
    for (Location l : p.locations()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "seeker_matching_location (job_seeker_id, governorate_code, locality_code)"
                  + " VALUES (:id, :gov, :loc) ON CONFLICT DO NOTHING")
          .param("id", v.jobSeekerId().value())
          .param("gov", l.governorateCode())
          .param("loc", l.localityCode())
          .update();
    }
  }

  @Override
  public List<SeekerMatchingView> findActiveWithProfile(JobSeekerId after, int limit) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "seeker_matching_view WHERE active AND profile IS NOT NULL AND (CAST(:after AS"
                + " uuid) IS NULL OR job_seeker_id > CAST(:after AS uuid)) ORDER BY job_seeker_id"
                + " LIMIT :limit")
        .param("after", after == null ? null : after.value(), java.sql.Types.OTHER)
        .param("limit", limit)
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<JobSeekerId> findAllIds(JobSeekerId after, int limit) {
    return jdbc
        .sql(
            "SELECT job_seeker_id FROM "
                + T
                + "seeker_matching_view WHERE (CAST(:after AS uuid) IS NULL OR job_seeker_id >"
                + " CAST(:after AS uuid)) ORDER BY job_seeker_id LIMIT :limit")
        .param("after", after == null ? null : after.value(), java.sql.Types.OTHER)
        .param("limit", limit)
        .query(UUID.class)
        .list()
        .stream()
        .map(JobSeekerId::new)
        .toList();
  }

  @Override
  public int delete(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "seeker_matching_view WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
  }

  private SeekerMatchingView map(java.sql.ResultSet rs) throws java.sql.SQLException {
    String profile = rs.getString("profile");
    String preference = rs.getString("preference");
    return new SeekerMatchingView(
        new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
        profile == null ? null : json.readSeeker(profile),
        rs.getInt("profile_version"),
        preference == null ? null : json.readPreference(preference),
        rs.getInt("preference_revision"),
        Sql.instant(rs, "preference_changed_at"),
        rs.getBoolean("visible_to_employers"),
        rs.getBoolean("active"),
        rs.getBoolean("behavior_consent"),
        Sql.instant(rs, "behavior_consent_changed_at"),
        Sql.instant(rs, "updated_at"));
  }
}
