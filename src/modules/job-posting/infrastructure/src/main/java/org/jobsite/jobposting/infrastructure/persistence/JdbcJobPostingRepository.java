package org.jobsite.jobposting.infrastructure.persistence;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.domain.model.ApplicationDeadline;
import org.jobsite.jobposting.domain.model.CodeType;
import org.jobsite.jobposting.domain.model.EmployerSource;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.jobposting.domain.model.GenderRequirement;
import org.jobsite.jobposting.domain.model.GenderRequirementType;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingContent;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.JobPostingPage;
import org.jobsite.jobposting.domain.model.JobPostingSearch;
import org.jobsite.jobposting.domain.model.JobPostingStatus;
import org.jobsite.jobposting.domain.model.LanguageProficiency;
import org.jobsite.jobposting.domain.model.PartnerSource;
import org.jobsite.jobposting.domain.model.PostingSource;
import org.jobsite.jobposting.domain.model.PostingVisibility;
import org.jobsite.jobposting.domain.model.RequiredSkill;
import org.jobsite.jobposting.domain.model.RetiredCodeFlag;
import org.jobsite.jobposting.domain.model.SkillImportance;
import org.jobsite.jobposting.domain.model.SourceAttribution;
import org.jobsite.jobposting.domain.model.StatusActorType;
import org.jobsite.jobposting.domain.model.StatusHistoryEntry;
import org.jobsite.jobposting.domain.model.VisibilityType;
import org.jobsite.jobposting.domain.model.WorkFormat;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Plain-SQL repository of the aggregate (P3-JDBC): root row with {@code UPDATE ... WHERE version},
 * child rows replaced or appended, history insert-only. Loading never re-validates a row.
 */
public final class JdbcJobPostingRepository implements JobPostingRepository {

  private static final int LOAD_CHUNK = 500;

  private static final String ROOT_COLUMNS =
      "id, source_type, employer_id, partner_id, external_job_ref, source_name, backlink_url,"
          + " hiring_organization_name, title, title_language, summary, summary_language,"
          + " occupation_code, contract_type, education_level, education_level_rank,"
          + " experience_min, experience_max, work_arrangement, location_governorate,"
          + " location_locality, gender_requirement, gender_justification, headcount, salary_min,"
          + " salary_max, salary_currency, deadline_date, auto_close, visibility,"
          + " visibility_audience, external_link, status, published_at, version";

  private final JdbcClient jdbc;

  public JdbcJobPostingRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // ------------------------------------------------------------------ writes

  @Override
  public Result<Void> add(JobPosting p) {
    bind(
            jdbc.sql(
                "INSERT INTO job_posting.job_posting (id, source_type, employer_id, partner_id, external_job_ref,"
                    + " source_name, backlink_url, hiring_organization_name, title, title_language,"
                    + " summary, summary_language, occupation_code, contract_type, education_level,"
                    + " education_level_rank, experience_min, experience_max, work_arrangement,"
                    + " location_governorate, location_locality, gender_requirement,"
                    + " gender_justification, headcount, salary_min, salary_max, salary_currency,"
                    + " deadline_date, auto_close, visibility, visibility_audience, external_link,"
                    + " status, published_at, version) VALUES (:id, :sourceType, :employerId,"
                    + " :partnerId, :ref, :sourceName, :backlink, :hiringOrg, :title, :titleLang,"
                    + " :summary, :summaryLang, :occupation, :contract, :education, :educationRank,"
                    + " :expMin, :expMax, :arrangement, :governorate, :locality, :gender,"
                    + " :genderJustification, :headcount, :salaryMin, :salaryMax, :currency,"
                    + " :deadline, :autoClose, :visibility, :audience, :link, :status, :publishedAt,"
                    + " 0)"),
            p)
        .update();
    writeChildren(p);
    writeHistory(p);
    return Result.success();
  }

  @Override
  public Result<Void> save(JobPosting p) {
    int updated =
        bind(
                jdbc.sql(
                    "UPDATE job_posting.job_posting SET partner_id = :partnerId, external_job_ref = :ref,"
                        + " source_name = :sourceName, backlink_url = :backlink,"
                        + " hiring_organization_name = :hiringOrg, title = :title,"
                        + " title_language = :titleLang, summary = :summary,"
                        + " summary_language = :summaryLang, occupation_code = :occupation,"
                        + " contract_type = :contract, education_level = :education,"
                        + " education_level_rank = :educationRank, experience_min = :expMin,"
                        + " experience_max = :expMax, work_arrangement = :arrangement,"
                        + " location_governorate = :governorate, location_locality = :locality,"
                        + " gender_requirement = :gender, gender_justification = :genderJustification,"
                        + " headcount = :headcount, salary_min = :salaryMin, salary_max = :salaryMax,"
                        + " salary_currency = :currency, deadline_date = :deadline,"
                        + " auto_close = :autoClose, visibility = :visibility,"
                        + " visibility_audience = :audience, external_link = :link,"
                        + " status = :status, published_at = :publishedAt, version = version + 1,"
                        + " updated_at = now() WHERE id = :id AND version = :expected"),
                p)
            .param("expected", p.version())
            .update();
    if (updated == 0) {
      return Result.failure(JobPostingErrors.concurrentModification());
    }
    writeChildren(p);
    writeHistory(p);
    return Result.success();
  }

  private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec s, JobPosting p) {
    JobPostingContent c = p.content();
    PostingSource src = p.source();
    EmployerSource employer = src instanceof EmployerSource e ? e : null;
    PartnerSource partner = src instanceof PartnerSource x ? x : null;
    Location location = c.workFormat().location();
    return s.param("id", p.id().value())
        .param("sourceType", src.type().name())
        .param("employerId", employer == null ? null : employer.employerId().value())
        .param("partnerId", partner == null ? null : partner.partnerId().value())
        .param("ref", partner == null ? null : partner.externalJobRef().value())
        .param("sourceName", partner == null ? null : partner.attribution().sourceName())
        .param("backlink", partner == null ? null : partner.attribution().backlinkUrl().toString())
        .param("hiringOrg", c.hiringOrganizationName())
        .param("title", c.title())
        .param("titleLang", c.titleLanguage() == null ? null : c.titleLanguage().name())
        .param("summary", c.summary())
        .param("summaryLang", c.summaryLanguage() == null ? null : c.summaryLanguage().name())
        .param("occupation", c.occupation() == null ? null : c.occupation().value())
        .param("contract", c.contractType() == null ? null : c.contractType().name())
        .param("education", c.educationLevel() == null ? null : c.educationLevel().code())
        .param("educationRank", c.educationLevel() == null ? null : c.educationLevel().rank())
        .param("expMin", c.experienceRange() == null ? null : c.experienceRange().minYears())
        .param("expMax", c.experienceRange() == null ? null : c.experienceRange().maxYears())
        .param("arrangement", c.workFormat().arrangement().name())
        .param("governorate", location == null ? null : location.governorateCode())
        .param("locality", location == null ? null : location.localityCode())
        .param("gender", c.genderRequirement().type().name())
        .param("genderJustification", c.genderRequirement().legalJustification())
        .param("headcount", c.headcount())
        .param("salaryMin", c.salaryRange() == null ? null : c.salaryRange().min())
        .param("salaryMax", c.salaryRange() == null ? null : c.salaryRange().max())
        .param(
            "currency", c.salaryRange() == null ? null : c.salaryRange().currency().getCurrencyCode())
        .param("deadline", c.deadline().date())
        .param("autoClose", c.deadline().autoClose())
        .param("visibility", c.visibility().type().name())
        .param("audience", c.visibility().audience())
        .param("link", c.externalLink() == null ? null : c.externalLink().toString())
        .param("status", p.status().name())
        .param("publishedAt", p.publishedAt() == null ? null : Timestamp.from(p.publishedAt()));
  }

  private void writeChildren(JobPosting p) {
    UUID id = p.id().value();
    jdbc.sql("DELETE FROM job_posting.job_posting_skill WHERE job_posting_id = :id").param("id", id).update();
    for (RequiredSkill s : p.content().requiredSkills()) {
      jdbc.sql(
              "INSERT INTO job_posting.job_posting_skill (job_posting_id, skill_code, importance)"
                  + " VALUES (:id, :code, :importance)")
          .param("id", id)
          .param("code", s.code().value())
          .param("importance", s.importance().name())
          .update();
    }
    jdbc.sql("DELETE FROM job_posting.job_posting_language WHERE job_posting_id = :id").param("id", id).update();
    for (LanguageProficiency l : p.content().languageRequirements()) {
      jdbc.sql(
              "INSERT INTO job_posting.job_posting_language (job_posting_id, language, level_code)"
                  + " VALUES (:id, :language, :level)")
          .param("id", id)
          .param("language", l.language().name())
          .param("level", l.levelCode())
          .update();
    }
    for (RetiredCodeFlag f : p.flaggedCodes()) {
      jdbc.sql(
              "INSERT INTO job_posting.job_posting_flagged_code (job_posting_id, code_type, code,"
                  + " retired_in_version) VALUES (:id, :type, :code, :version)"
                  + " ON CONFLICT DO NOTHING")
          .param("id", id)
          .param("type", f.type().name())
          .param("code", f.code())
          .param("version", f.retiredIn().value())
          .update();
    }
  }

  private void writeHistory(JobPosting p) {
    UUID id = p.id().value();
    int persisted =
        jdbc.sql(
                "SELECT coalesce(max(sequence), 0) FROM job_posting.job_posting_status_history"
                    + " WHERE job_posting_id = :id")
            .param("id", id)
            .query(Integer.class)
            .single();
    for (StatusHistoryEntry e : p.statusHistory()) {
      if (e.sequence() <= persisted) {
        continue;
      }
      jdbc.sql(
              "INSERT INTO job_posting.job_posting_status_history (job_posting_id, sequence, from_status,"
                  + " to_status, at, actor, actor_id, reason, moderator_note) VALUES (:id, :seq,"
                  + " :from, :to, :at, :actor, :actorId, :reason, :note)")
          .param("id", id)
          .param("seq", e.sequence())
          .param("from", e.from() == null ? null : e.from().name())
          .param("to", e.to().name())
          .param("at", Timestamp.from(e.at()))
          .param("actor", e.actor().name())
          .param("actorId", e.actorId())
          .param("reason", e.reason())
          .param("note", e.moderatorNote())
          .update();
    }
  }

  // ------------------------------------------------------------------ reads

  @Override
  public Optional<JobPosting> findById(JobPostingId id) {
    return loadAll(List.of(id.value())).stream().findFirst();
  }

  @Override
  public Optional<JobPosting> findByPartnerRef(PartnerId partnerId, ExternalJobRef ref) {
    List<UUID> ids =
        jdbc.sql(
                "SELECT id FROM job_posting.job_posting WHERE source_type = 'PARTNER' AND partner_id = :p"
                    + " AND external_job_ref = :r")
            .param("p", partnerId.value())
            .param("r", ref.value())
            .query(UUID.class)
            .list();
    return loadAll(ids).stream().findFirst();
  }

  @Override
  public List<JobPostingId> findActiveIdsByEmployer(EmployerId employerId) {
    return jdbc.sql(
            "SELECT id FROM job_posting.job_posting WHERE employer_id = :e AND status = 'ACTIVE' ORDER BY id")
        .param("e", employerId.value())
        .query(UUID.class)
        .list()
        .stream()
        .map(JobPostingId::new)
        .toList();
  }

  @Override
  public List<JobPostingId> findExpiryDue(LocalDate today, int limit) {
    return jdbc.sql(
            "SELECT id FROM job_posting.job_posting WHERE status = 'ACTIVE' AND auto_close = true"
                + " AND deadline_date < :today ORDER BY deadline_date, id LIMIT :limit")
        .param("today", today)
        .param("limit", limit)
        .query(UUID.class)
        .list()
        .stream()
        .map(JobPostingId::new)
        .toList();
  }

  @Override
  public List<JobPostingId> findUsingCodes(CodeType type, Set<String> codes) {
    if (codes.isEmpty()) {
      return List.of();
    }
    String sql =
        type == CodeType.SKILL
            ? "SELECT DISTINCT p.id FROM job_posting.job_posting p JOIN job_posting.job_posting_skill s"
                + " ON s.job_posting_id = p.id WHERE p.status <> 'ARCHIVED'"
                + " AND s.skill_code IN (:codes)"
            : "SELECT p.id FROM job_posting.job_posting p WHERE p.status <> 'ARCHIVED'"
                + " AND p.occupation_code IN (:codes)";
    return jdbc.sql(sql).param("codes", List.copyOf(codes)).query(UUID.class).list().stream()
        .map(JobPostingId::new)
        .toList();
  }

  @Override
  public JobPostingPage search(JobPostingSearch search, int page, int size) {
    StringBuilder where = new StringBuilder(" WHERE 1 = 1");
    Map<String, Object> params = new LinkedHashMap<>();
    if (!search.statuses().isEmpty()) {
      where.append(" AND status IN (:statuses)");
      params.put("statuses", search.statuses().stream().map(Enum::name).toList());
    }
    if (search.source() != null) {
      where.append(" AND source_type = :source");
      params.put("source", search.source().name());
    }
    if (search.employerId() != null) {
      where.append(" AND employer_id = :employer");
      params.put("employer", search.employerId().value());
    }
    JdbcClient.StatementSpec count = jdbc.sql("SELECT count(*) FROM job_posting.job_posting" + where);
    for (Map.Entry<String, Object> e : params.entrySet()) {
      count = count.param(e.getKey(), e.getValue());
    }
    long total = count.query(Long.class).single();
    JdbcClient.StatementSpec ids =
        jdbc.sql(
            "SELECT id FROM job_posting.job_posting"
                + where
                + " ORDER BY published_at DESC NULLS LAST, id LIMIT :limit OFFSET :offset");
    for (Map.Entry<String, Object> e : params.entrySet()) {
      ids = ids.param(e.getKey(), e.getValue());
    }
    List<UUID> page1 =
        ids.param("limit", size).param("offset", (long) page * size).query(UUID.class).list();
    return new JobPostingPage(loadAll(page1), total);
  }

  @Override
  public List<JobPosting> findPublishedBetween(Instant from, Instant to) {
    List<UUID> ids =
        jdbc.sql(
                "SELECT id FROM job_posting.job_posting WHERE status IN ('ACTIVE', 'PAUSED', 'EXPIRED',"
                    + " 'ARCHIVED', 'SUSPENDED') AND published_at >= :from AND published_at < :to"
                    + " ORDER BY published_at, id")
            .param("from", Timestamp.from(from))
            .param("to", Timestamp.from(to))
            .query(UUID.class)
            .list();
    return loadAll(ids);
  }

  /** Loads aggregates in the order of {@code ids}; child rows come in one query per table. */
  private List<JobPosting> loadAll(List<UUID> ids) {
    List<JobPosting> out = new ArrayList<>();
    for (int i = 0; i < ids.size(); i += LOAD_CHUNK) {
      out.addAll(loadChunk(ids.subList(i, Math.min(i + LOAD_CHUNK, ids.size()))));
    }
    return out;
  }

  private List<JobPosting> loadChunk(List<UUID> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<UUID, Root> roots = new HashMap<>();
    jdbc.sql("SELECT " + ROOT_COLUMNS + " FROM job_posting.job_posting WHERE id IN (:ids)")
        .param("ids", ids)
        .query((rs, n) -> new Root(rs))
        .list()
        .forEach(r -> roots.put(r.id, r));
    Map<UUID, Set<RequiredSkill>> skills = new HashMap<>();
    jdbc.sql(
            "SELECT job_posting_id, skill_code, importance FROM job_posting.job_posting_skill"
                + " WHERE job_posting_id IN (:ids) ORDER BY skill_code")
        .param("ids", ids)
        .query(
            rs -> {
              skills
                  .computeIfAbsent(rs.getObject(1, UUID.class), k -> new LinkedHashSet<>())
                  .add(
                      new RequiredSkill(
                          new SkillCode(rs.getString(2)), SkillImportance.valueOf(rs.getString(3))));
            });
    Map<UUID, Set<LanguageProficiency>> languages = new HashMap<>();
    jdbc.sql(
            "SELECT job_posting_id, language, level_code FROM job_posting.job_posting_language"
                + " WHERE job_posting_id IN (:ids) ORDER BY language")
        .param("ids", ids)
        .query(
            rs -> {
              languages
                  .computeIfAbsent(rs.getObject(1, UUID.class), k -> new LinkedHashSet<>())
                  .add(new LanguageProficiency(Language.valueOf(rs.getString(2)), rs.getString(3)));
            });
    Map<UUID, List<StatusHistoryEntry>> history = new HashMap<>();
    jdbc.sql(
            "SELECT job_posting_id, sequence, from_status, to_status, at, actor, actor_id, reason,"
                + " moderator_note FROM job_posting.job_posting_status_history WHERE job_posting_id IN (:ids)"
                + " ORDER BY job_posting_id, sequence")
        .param("ids", ids)
        .query(
            rs -> {
              history
                  .computeIfAbsent(rs.getObject(1, UUID.class), k -> new ArrayList<>())
                  .add(
                      new StatusHistoryEntry(
                          rs.getInt(2),
                          status(rs.getString(3)),
                          JobPostingStatus.valueOf(rs.getString(4)),
                          rs.getTimestamp(5).toInstant(),
                          StatusActorType.valueOf(rs.getString(6)),
                          rs.getObject(7, UUID.class),
                          rs.getString(8),
                          rs.getString(9)));
            });
    Map<UUID, Set<RetiredCodeFlag>> flags = new HashMap<>();
    jdbc.sql(
            "SELECT job_posting_id, code_type, code, retired_in_version FROM job_posting.job_posting_flagged_code"
                + " WHERE job_posting_id IN (:ids)")
        .param("ids", ids)
        .query(
            rs -> {
              flags
                  .computeIfAbsent(rs.getObject(1, UUID.class), k -> new LinkedHashSet<>())
                  .add(
                      new RetiredCodeFlag(
                          CodeType.valueOf(rs.getString(2)),
                          rs.getString(3),
                          new TaxonomyVersion(rs.getLong(4))));
            });
    List<JobPosting> out = new ArrayList<>();
    for (UUID id : ids) {
      Root r = roots.get(id);
      if (r != null) {
        out.add(
            r.toAggregate(
                skills.getOrDefault(id, Set.of()),
                languages.getOrDefault(id, Set.of()),
                history.getOrDefault(id, List.of()),
                flags.getOrDefault(id, Set.of())));
      }
    }
    return out;
  }

  private static JobPostingStatus status(String s) {
    return s == null ? null : JobPostingStatus.valueOf(s);
  }

  /** One {@code job_posting} row. */
  private static final class Root {
    final UUID id;
    final long version;
    final PostingSource source;
    final JobPostingStatus status;
    final Instant publishedAt;
    final String title;
    final Language titleLanguage;
    final String summary;
    final Language summaryLanguage;
    final OccupationCode occupation;
    final ContractType contractType;
    final EducationLevel education;
    final ExperienceRange experience;
    final WorkFormat work;
    final GenderRequirement gender;
    final int headcount;
    final SalaryRange salary;
    final ApplicationDeadline deadline;
    final PostingVisibility visibility;
    final URI link;
    final String hiringOrg;

    Root(ResultSet rs) throws SQLException {
      id = rs.getObject("id", UUID.class);
      version = rs.getLong("version");
      if ("PARTNER".equals(rs.getString("source_type"))) {
        source =
            new PartnerSource(
                new PartnerId(rs.getObject("partner_id", UUID.class)),
                new ExternalJobRef(rs.getString("external_job_ref")),
                new SourceAttribution(
                    rs.getString("source_name"), URI.create(rs.getString("backlink_url"))));
      } else {
        source = new EmployerSource(new EmployerId(rs.getObject("employer_id", UUID.class)));
      }
      status = JobPostingStatus.valueOf(rs.getString("status"));
      Timestamp published = rs.getTimestamp("published_at");
      publishedAt = published == null ? null : published.toInstant();
      title = rs.getString("title");
      titleLanguage = language(rs.getString("title_language"));
      summary = rs.getString("summary");
      summaryLanguage = language(rs.getString("summary_language"));
      String occ = rs.getString("occupation_code");
      occupation = occ == null ? null : new OccupationCode(occ);
      String contract = rs.getString("contract_type");
      contractType = contract == null ? null : ContractType.valueOf(contract);
      String edu = rs.getString("education_level");
      int rank = rs.getInt("education_level_rank");
      education = edu == null ? null : new EducationLevel(edu, rs.wasNull() ? 0 : rank);
      Integer min = (Integer) rs.getObject("experience_min");
      Integer max = (Integer) rs.getObject("experience_max");
      experience = min == null && max == null ? null : new ExperienceRange(min, max);
      String gov = rs.getString("location_governorate");
      work =
          new WorkFormat(
              WorkArrangement.valueOf(rs.getString("work_arrangement")),
              gov == null ? null : new Location(gov, rs.getString("location_locality")));
      gender =
          new GenderRequirement(
              GenderRequirementType.valueOf(rs.getString("gender_requirement")),
              rs.getString("gender_justification"));
      headcount = rs.getInt("headcount");
      BigDecimal sMin = rs.getBigDecimal("salary_min");
      BigDecimal sMax = rs.getBigDecimal("salary_max");
      String currency = rs.getString("salary_currency");
      salary =
          sMin == null && sMax == null
              ? null
              : new SalaryRange(sMin, sMax, currency == null ? null : Currency.getInstance(currency.trim()));
      deadline =
          new ApplicationDeadline(
              rs.getObject("deadline_date", LocalDate.class), rs.getBoolean("auto_close"));
      String audience = rs.getString("visibility_audience");
      visibility = new PostingVisibility(VisibilityType.valueOf(rs.getString("visibility")), audience);
      String external = rs.getString("external_link");
      link = external == null ? null : URI.create(external);
      hiringOrg = rs.getString("hiring_organization_name");
    }

    private static Language language(String s) {
      return s == null ? null : Language.valueOf(s.trim());
    }

    JobPosting toAggregate(
        Set<RequiredSkill> skills,
        Set<LanguageProficiency> languages,
        List<StatusHistoryEntry> history,
        Set<RetiredCodeFlag> flags) {
      JobPostingContent content =
          new JobPostingContent(
              title,
              titleLanguage,
              summary,
              summaryLanguage,
              occupation,
              skills,
              contractType,
              education,
              experience,
              work,
              gender,
              headcount,
              languages,
              salary,
              deadline,
              visibility,
              link,
              hiringOrg);
      return JobPosting.restore(
          new JobPostingId(id), version, source, content, status, publishedAt, history, flags);
    }
  }
}
