package org.jobsite.jobseekerprofile.infrastructure.persistence;

import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.bool;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.date;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.instant;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.month;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.ts;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.uuid;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.yearMonth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.Address;
import org.jobsite.jobseekerprofile.domain.model.BehaviorConsent;
import org.jobsite.jobseekerprofile.domain.model.ContactInfo;
import org.jobsite.jobseekerprofile.domain.model.DeactivationInfo;
import org.jobsite.jobseekerprofile.domain.model.EducationEntry;
import org.jobsite.jobseekerprofile.domain.model.EducationEntryId;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.ExperienceEntryId;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.model.Money;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ParseDecision;
import org.jobsite.jobseekerprofile.domain.model.ParseDecisionType;
import org.jobsite.jobseekerprofile.domain.model.PersonName;
import org.jobsite.jobseekerprofile.domain.model.ProfileSuggestion;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.PublicProfileLink;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.model.ResumeFileType;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.domain.model.SkillEntry;
import org.jobsite.jobseekerprofile.domain.model.SkillEntryId;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillType;
import org.jobsite.jobseekerprofile.domain.model.SocialLink;
import org.jobsite.jobseekerprofile.domain.model.SupplementaryDocument;
import org.jobsite.jobseekerprofile.domain.model.TrainingEntry;
import org.jobsite.jobseekerprofile.domain.model.TrainingEntryId;
import org.jobsite.jobseekerprofile.domain.model.UserText;
import org.jobsite.jobseekerprofile.domain.model.WorkExperienceEntry;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link JobSeekerRepository} on schema {@code job_seeker_profile} (package §11). The root row
 * carries the version; child rows are replaced on every save. Loads for a change take the row lock
 * ({@code SELECT … FOR UPDATE}), so concurrent changes of one seeker are serialised (I08).
 */
public final class JdbcJobSeekerRepository implements JobSeekerRepository {

  private static final String T = "job_seeker_profile.";
  private static final List<String> CHILD_TABLES =
      List.of(
          "education_entry",
          "experience_entry",
          "skill_entry",
          "training_entry",
          "social_link",
          "resume",
          "profile_suggestion",
          "parse_decision",
          "supplementary_document");

  private final JdbcClient jdbc;
  private final ObjectMapper json;

  public JdbcJobSeekerRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  // ------------------------------------------------------------------ reads

  @Override
  public Optional<JobSeeker> findById(JobSeekerId id) {
    return load("SELECT * FROM " + T + "job_seeker WHERE id = :id", id);
  }

  @Override
  public Optional<JobSeeker> findByIdForUpdate(JobSeekerId id) {
    return load("SELECT * FROM " + T + "job_seeker WHERE id = :id FOR UPDATE", id);
  }

  private Optional<JobSeeker> load(String sql, JobSeekerId id) {
    Optional<Row> row = jdbc.sql(sql).param("id", id.value()).query(this::row).optional();
    return row.map(this::assemble);
  }

  @Override
  public Optional<JobSeeker> findByPublicLinkToken(String token) {
    return jdbc.sql("SELECT * FROM " + T + "job_seeker WHERE public_link_token = :t")
        .param("t", token)
        .query(this::row)
        .optional()
        .map(this::assemble);
  }

  @Override
  public boolean existsByEmail(EmailAddress email) {
    return exists("email", email.value());
  }

  @Override
  public boolean existsByMobile(MobileNumber mobile) {
    return exists("mobile", mobile.e164());
  }

  private boolean exists(String column, String value) {
    return jdbc.sql("SELECT count(*) FROM " + T + "job_seeker WHERE " + column + " = :v")
            .param("v", value)
            .query(Long.class)
            .single()
        > 0;
  }

  @Override
  public List<JobSeekerId> findIdsHoldingSkills(Set<SkillCode> codes) {
    if (codes.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "SELECT DISTINCT job_seeker_id FROM " + T + "skill_entry WHERE skill_code IN (:codes)")
        .param("codes", codes.stream().map(SkillCode::value).toList())
        .query((rs, i) -> new JobSeekerId(uuid(rs, "job_seeker_id")))
        .list();
  }

  @Override
  public List<JobSeeker> search(AccountStatus status, int page, int size) {
    String where = status == null ? "" : " WHERE account_status = :s";
    var spec =
        jdbc.sql(
            "SELECT * FROM "
                + T
                + "job_seeker"
                + where
                + " ORDER BY registered_at, id LIMIT :limit OFFSET :offset");
    if (status != null) {
      spec = spec.param("s", status.name());
    }
    return spec
        .param("limit", size)
        .param("offset", (long) page * size)
        .query(this::row)
        .list()
        .stream()
        .map(this::assemble)
        .toList();
  }

  @Override
  public long count(AccountStatus status) {
    if (status == null) {
      return jdbc.sql("SELECT count(*) FROM " + T + "job_seeker").query(Long.class).single();
    }
    return jdbc.sql("SELECT count(*) FROM " + T + "job_seeker WHERE account_status = :s")
        .param("s", status.name())
        .query(Long.class)
        .single();
  }

  // ------------------------------------------------------------------ writes

  @Override
  public Result<Void> add(JobSeeker seeker) {
    try {
      writeRoot(seeker, true);
    } catch (DuplicateKeyException e) {
      String message = String.valueOf(e.getMostSpecificCause().getMessage());
      if (message.contains("uq_job_seeker_email")) {
        return Result.failure(JobSeekerProfileErrors.emailTaken());
      }
      if (message.contains("uq_job_seeker_mobile")) {
        return Result.failure(JobSeekerProfileErrors.mobileTaken());
      }
      throw e;
    }
    writeChildren(seeker);
    return Result.success();
  }

  @Override
  public void save(JobSeeker seeker) {
    writeRoot(seeker, false);
    for (String table : CHILD_TABLES) {
      jdbc.sql("DELETE FROM " + T + table + " WHERE job_seeker_id = :id")
          .param("id", seeker.id().value())
          .update();
    }
    writeChildren(seeker);
  }

  private void writeRoot(JobSeeker s, boolean insert) {
    JobSeeker.Snapshot x = s.snapshot();
    String cols =
        "first_name = :firstName, last_name = :lastName, email = :email, mobile = :mobile,"
            + " gender = :gender, preferred_language = :language, account_status = :status,"
            + " onboarding_level = :level, recent_salary_amount = :salaryAmount,"
            + " recent_salary_currency = :salaryCurrency, current_governorate = :curGov,"
            + " current_locality = :curLoc, current_line = :curLine,"
            + " permanent_governorate = :permGov, permanent_locality = :permLoc,"
            + " permanent_line = :permLine, bio = :bio, bio_language = :bioLang,"
            + " personal_statement = :statement, personal_statement_language = :statementLang,"
            + " preferences = CAST(:preferences AS jsonb), visibility = :visibility,"
            + " behavior_consent_given = :consent, behavior_consent_changed_at = :consentAt,"
            + " public_link_token = :token, public_link_created_at = :tokenAt,"
            + " public_fields = CAST(:publicFields AS jsonb), parse_failed = :parseFailed,"
            + " deactivation_reason = :deactReason, deactivated_by_admin = :deactByAdmin,"
            + " deactivated_at = :deactAt, nudges_dismissed_at = :nudgesAt,"
            + " registered_at = :registeredAt, deleted_at = :deletedAt";
    String sql =
        insert
            ? "INSERT INTO "
                + T
                + "job_seeker (id, first_name, last_name, email, mobile, gender,"
                + " preferred_language, account_status, onboarding_level, recent_salary_amount,"
                + " recent_salary_currency, current_governorate, current_locality, current_line,"
                + " permanent_governorate, permanent_locality, permanent_line, bio, bio_language,"
                + " personal_statement, personal_statement_language, preferences, visibility,"
                + " behavior_consent_given, behavior_consent_changed_at, public_link_token,"
                + " public_link_created_at, public_fields, parse_failed, deactivation_reason,"
                + " deactivated_by_admin, deactivated_at, nudges_dismissed_at, registered_at,"
                + " deleted_at, version) VALUES (:id, :firstName, :lastName, :email, :mobile,"
                + " :gender, :language, :status, :level, :salaryAmount, :salaryCurrency, :curGov,"
                + " :curLoc, :curLine, :permGov, :permLoc, :permLine, :bio, :bioLang, :statement,"
                + " :statementLang, CAST(:preferences AS jsonb), :visibility, :consent,"
                + " :consentAt, :token, :tokenAt, CAST(:publicFields AS jsonb), :parseFailed,"
                + " :deactReason, :deactByAdmin, :deactAt, :nudgesAt, :registeredAt, :deletedAt,"
                + " 0)"
            : "UPDATE "
                + T
                + "job_seeker SET "
                + cols
                + ", version = version + 1 WHERE id = :id AND version = :version";
    Address cur = x.currentAddress();
    Address perm = x.permanentAddress();
    int rows =
        jdbc.sql(sql)
            .param("id", x.id().value())
            .param("firstName", x.name() == null ? null : x.name().firstName())
            .param("lastName", x.name() == null ? null : x.name().lastName())
            .param("email", x.contact() == null ? null : x.contact().email().value())
            .param("mobile", x.contact() == null ? null : x.contact().mobile().e164())
            .param("gender", x.gender() == null ? null : x.gender().name())
            .param(
                "language",
                (x.preferredLanguage() == null ? Language.AR : x.preferredLanguage())
                    .name()
                    .toLowerCase(Locale.ROOT))
            .param("status", x.accountStatus().name())
            .param("level", (short) x.onboardingLevel().number())
            .param("salaryAmount", x.recentSalary() == null ? null : x.recentSalary().amount())
            .param(
                "salaryCurrency",
                x.recentSalary() == null ? null : x.recentSalary().currency().getCurrencyCode())
            .param("curGov", cur == null ? null : cur.location().governorateCode())
            .param("curLoc", cur == null ? null : cur.location().localityCode())
            .param("curLine", cur == null ? null : cur.line())
            .param("permGov", perm == null ? null : perm.location().governorateCode())
            .param("permLoc", perm == null ? null : perm.location().localityCode())
            .param("permLine", perm == null ? null : perm.line())
            .param("bio", x.bio() == null ? null : x.bio().text())
            .param("bioLang", lang(x.bio()))
            .param("statement", x.personalStatement() == null ? null : x.personalStatement().text())
            .param("statementLang", lang(x.personalStatement()))
            .param("preferences", preferencesJson(x.preferences()))
            .param("visibility", x.visibility().name())
            .param("consent", x.behaviorConsent().given())
            .param("consentAt", ts(x.behaviorConsent().changedAt()))
            .param("token", x.publicProfileLink() == null ? null : x.publicProfileLink().token())
            .param(
                "tokenAt",
                x.publicProfileLink() == null ? null : ts(x.publicProfileLink().createdAt()))
            .param("publicFields", publicFieldsJson(x.publicFields()))
            .param("parseFailed", x.parseFailed())
            .param("deactReason", x.deactivation() == null ? null : x.deactivation().reason())
            .param("deactByAdmin", x.deactivation() == null ? null : x.deactivation().byAdmin())
            .param("deactAt", x.deactivation() == null ? null : ts(x.deactivation().at()))
            .param("nudgesAt", ts(x.nudgesDismissedAt()))
            .param("registeredAt", ts(x.registeredAt()))
            .param("deletedAt", ts(x.deletedAt()))
            .param("version", s.version())
            .update();
    if (rows != 1) {
      throw new OptimisticLockingFailureException(
          "job_seeker " + x.id().value() + " changed concurrently (version " + s.version() + ")");
    }
  }

  private static String lang(UserText t) {
    return t == null || t.language() == null ? null : t.language().name().toLowerCase(Locale.ROOT);
  }

  private void writeChildren(JobSeeker s) {
    JobSeeker.Snapshot x = s.snapshot();
    var id = x.id().value();
    short pos = 0;
    for (EducationEntry e : x.educationEntries()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "education_entry (id, job_seeker_id, education_level, field_of_study,"
                  + " institution, start_date, end_date, position)"
                  + " VALUES (:id, :s, :level, :field, :inst, :start, :end, :pos)")
          .param("id", e.id().value())
          .param("s", id)
          .param("level", e.educationLevel())
          .param("field", e.fieldOfStudy())
          .param("inst", e.institution())
          .param("start", e.startDate())
          .param("end", e.endDate())
          .param("pos", pos++)
          .update();
    }
    pos = 0;
    for (WorkExperienceEntry e : x.experienceEntries()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "experience_entry (id, job_seeker_id, company, occupation_code, role_title,"
                  + " from_month, to_month, position)"
                  + " VALUES (:id, :s, :company, :occ, :role, :from, :to, :pos)")
          .param("id", e.id().value())
          .param("s", id)
          .param("company", e.company())
          .param("occ", e.occupation() == null ? null : e.occupation().value())
          .param("role", e.roleTitle())
          .param("from", month(e.from()))
          .param("to", month(e.to()))
          .param("pos", pos++)
          .update();
    }
    pos = 0;
    for (SkillEntry e : x.skillEntries()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "skill_entry (id, job_seeker_id, skill_code, importance, skill_type, source,"
                  + " retired_flag, position)"
                  + " VALUES (:id, :s, :code, :imp, :type, :source, :retired, :pos)")
          .param("id", e.id().value())
          .param("s", id)
          .param("code", e.skillCode().value())
          .param("imp", e.importance().name())
          .param("type", e.skillType().name())
          .param("source", e.source().name())
          .param("retired", e.retiredFlag())
          .param("pos", pos++)
          .update();
    }
    pos = 0;
    for (TrainingEntry e : x.trainingEntries()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "training_entry (id, job_seeker_id, training_program_code, title, issuer,"
                  + " training_date, position)"
                  + " VALUES (:id, :s, :code, :title, :issuer, :date, :pos)")
          .param("id", e.id().value())
          .param("s", id)
          .param("code", e.program() == null ? null : e.program().value())
          .param("title", e.title())
          .param("issuer", e.issuer())
          .param("date", e.date())
          .param("pos", pos++)
          .update();
    }
    pos = 0;
    for (SocialLink l : x.socialLinks()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "social_link (job_seeker_id, position, label, url)"
                  + " VALUES (:s, :pos, :label, :url)")
          .param("s", id)
          .param("pos", pos++)
          .param("label", l.label())
          .param("url", l.url().toString())
          .update();
    }
    for (Resume r : x.resumes()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "resume (id, job_seeker_id, document_id, file_type, uploaded_at, is_current)"
                  + " VALUES (:id, :s, :doc, :type, :at, :current)")
          .param("id", r.id().value())
          .param("s", id)
          .param("doc", r.documentId().value())
          .param("type", r.fileType().name())
          .param("at", ts(r.uploadedAt()))
          .param("current", r.current())
          .update();
    }
    pos = 0;
    for (ProfileSuggestion p : x.pendingSuggestions()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "profile_suggestion (job_seeker_id, field_id, resume_id, parsed_resume_id,"
                  + " section, raw_value, normalized_value, confidence, needs_review, position)"
                  + " VALUES (:s, :field, :resume, :parsed, :section, :raw, :norm, :conf,"
                  + " :review, :pos)")
          .param("s", id)
          .param("field", p.fieldId())
          .param("resume", p.resumeId().value())
          .param("parsed", p.parsedResumeId())
          .param("section", p.section())
          .param("raw", p.rawValue() == null ? "" : p.rawValue())
          .param("norm", p.normalizedValue())
          .param("conf", (short) p.confidence())
          .param("review", p.needsReview())
          .param("pos", pos++)
          .update();
    }
    for (ParseDecision d : x.parseDecisions()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "parse_decision (job_seeker_id, resume_id, field_id, decision,"
                  + " corrected_value, decided_at)"
                  + " VALUES (:s, :resume, :field, :decision, :value, :at)")
          .param("s", id)
          .param("resume", d.resumeId().value())
          .param("field", d.fieldId())
          .param("decision", d.decision().name())
          .param("value", d.correctedValue())
          .param("at", ts(d.decidedAt()))
          .update();
    }
    pos = 0;
    for (SupplementaryDocument d : x.supplementaryDocuments()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "supplementary_document (document_id, job_seeker_id, display_name,"
                  + " uploaded_at, position) VALUES (:doc, :s, :name, :at, :pos)")
          .param("doc", d.documentId().value())
          .param("s", id)
          .param("name", d.displayName())
          .param("at", ts(d.uploadedAt()))
          .param("pos", pos++)
          .update();
    }
  }

  // ------------------------------------------------------------------ jsonb

  String preferencesJson(JobPreference p) {
    ObjectNode root = json.createObjectNode();
    if (p != null && !p.isEmpty()) {
      putSorted(root, "jobTypes", p.jobTypes().stream().map(Enum::name).toList());
      putSorted(root, "industryCodes", List.copyOf(p.industryCodes()));
      if (!p.locations().isEmpty()) {
        ArrayNode locations = root.putArray("locations");
        p.locations().stream()
            .sorted(Comparator.comparing(Location::governorateCode))
            .forEach(l ->
                locations
                    .addObject()
                    .put("governorate", l.governorateCode())
                    .put("locality", l.localityCode()));
      }
      SalaryRange s = p.salaryRange();
      if (s != null) {
        ObjectNode salary = root.putObject("salaryRange");
        salary.put("min", s.min());
        salary.put("max", s.max());
        salary.put("currency", s.currency() == null ? null : s.currency().getCurrencyCode());
      }
      putSorted(root, "workArrangements", p.workArrangements().stream().map(Enum::name).toList());
    }
    return write(root);
  }

  private static void putSorted(ObjectNode root, String field, List<String> values) {
    if (!values.isEmpty()) {
      ArrayNode a = root.putArray(field);
      values.stream().sorted().forEach(a::add);
    }
  }

  JobPreference readPreferences(String text) {
    JsonNode n = read(text);
    Set<ContractType> jobTypes = new LinkedHashSet<>();
    n.path("jobTypes").forEach(v -> jobTypes.add(ContractType.valueOf(v.asText())));
    Set<String> industries = new LinkedHashSet<>();
    n.path("industryCodes").forEach(v -> industries.add(v.asText()));
    Set<Location> locations = new LinkedHashSet<>();
    n.path("locations")
        .forEach(v ->
            locations.add(
                new Location(
                    v.path("governorate").asText(),
                    v.path("locality").isNull() || v.path("locality").isMissingNode()
                        ? null
                        : v.path("locality").asText())));
    SalaryRange salary = null;
    JsonNode s = n.path("salaryRange");
    if (s.isObject()) {
      salary =
          new SalaryRange(
              decimal(s.path("min")),
              decimal(s.path("max")),
              s.path("currency").isTextual()
                  ? Currency.getInstance(s.path("currency").asText())
                  : null);
    }
    Set<WorkArrangement> arrangements = new LinkedHashSet<>();
    n.path("workArrangements").forEach(v -> arrangements.add(WorkArrangement.valueOf(v.asText())));
    return new JobPreference(jobTypes, industries, locations, salary, arrangements);
  }

  private static BigDecimal decimal(JsonNode n) {
    return n.isNumber() ? n.decimalValue() : null;
  }

  String publicFieldsJson(Set<PublicField> fields) {
    ArrayNode a = json.createArrayNode();
    fields.stream().map(Enum::name).sorted().forEach(a::add);
    return write(a);
  }

  Set<PublicField> readPublicFields(String text) {
    Set<PublicField> out = EnumSet.noneOf(PublicField.class);
    read(text).forEach(v -> out.add(PublicField.valueOf(v.asText())));
    return out;
  }

  private String write(JsonNode node) {
    try {
      return json.writeValueAsString(node);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot write jsonb", e);
    }
  }

  private JsonNode read(String text) {
    try {
      return json.readTree(text == null ? "{}" : text);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot read jsonb", e);
    }
  }

  // ------------------------------------------------------------------ mapping

  /** The root row, before the children are loaded. */
  private record Row(JobSeeker.Snapshot partial, long version) {}

  private Row row(ResultSet rs, int i) throws SQLException {
    JobSeekerId id = new JobSeekerId(uuid(rs, "id"));
    String first = rs.getString("first_name");
    String email = rs.getString("email");
    String gender = rs.getString("gender");
    String language = rs.getString("preferred_language");
    BigDecimal amount = rs.getBigDecimal("recent_salary_amount");
    String token = rs.getString("public_link_token");
    String reason = rs.getString("deactivation_reason");
    Boolean byAdmin = bool(rs, "deactivated_by_admin");
    var deactivatedAt = instant(rs, "deactivated_at");
    JobSeeker.Snapshot partial =
        new JobSeeker.Snapshot(
            id,
            AccountStatus.valueOf(rs.getString("account_status")),
            first == null ? null : new PersonName(first, rs.getString("last_name")),
            email == null
                ? null
                : new ContactInfo(
                    new EmailAddress(email), new MobileNumber(rs.getString("mobile"))),
            gender == null ? null : Gender.valueOf(gender),
            language == null ? null : Language.valueOf(language.toUpperCase(Locale.ROOT)),
            OnboardingLevel.ofNumber(rs.getShort("onboarding_level")),
            instant(rs, "registered_at"),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            amount == null
                ? null
                : new Money(
                    amount, Currency.getInstance(rs.getString("recent_salary_currency").strip())),
            address(rs, "current"),
            address(rs, "permanent"),
            List.of(),
            text(rs.getString("bio"), rs.getString("bio_language")),
            text(rs.getString("personal_statement"), rs.getString("personal_statement_language")),
            readPreferences(rs.getString("preferences")),
            ProfileVisibility.valueOf(rs.getString("visibility")),
            new BehaviorConsent(
                rs.getBoolean("behavior_consent_given"),
                instant(rs, "behavior_consent_changed_at")),
            token == null
                ? null
                : new PublicProfileLink(token, instant(rs, "public_link_created_at")),
            readPublicFields(rs.getString("public_fields")),
            List.of(),
            List.of(),
            List.of(),
            rs.getBoolean("parse_failed"),
            List.of(),
            byAdmin == null && reason == null && deactivatedAt == null
                ? null
                : new DeactivationInfo(reason, Boolean.TRUE.equals(byAdmin), deactivatedAt),
            instant(rs, "nudges_dismissed_at"),
            instant(rs, "deleted_at"));
    return new Row(partial, rs.getLong("version"));
  }

  private static Address address(ResultSet rs, String prefix) throws SQLException {
    String gov = rs.getString(prefix + "_governorate");
    return gov == null
        ? null
        : new Address(
            new Location(gov, rs.getString(prefix + "_locality")), rs.getString(prefix + "_line"));
  }

  private static UserText text(String text, String language) {
    return text == null
        ? null
        : new UserText(
            text, language == null ? null : Language.valueOf(language.toUpperCase(Locale.ROOT)));
  }

  private <R> List<R> children(
      String table, Object id, String order, org.springframework.jdbc.core.RowMapper<R> mapper) {
    return jdbc.sql("SELECT * FROM " + T + table + " WHERE job_seeker_id = :id ORDER BY " + order)
        .param("id", id)
        .query(mapper)
        .list();
  }

  private JobSeeker assemble(Row row) {
    JobSeeker.Snapshot p = row.partial();
    var id = p.id().value();
    List<EducationEntry> education =
        children(
            "education_entry",
            id,
            "position",
            (rs, i) ->
                new EducationEntry(
                    new EducationEntryId(uuid(rs, "id")),
                    rs.getString("education_level"),
                    rs.getString("field_of_study"),
                    rs.getString("institution"),
                    date(rs, "start_date"),
                    date(rs, "end_date")));
    List<WorkExperienceEntry> experience =
        children(
            "experience_entry",
            id,
            "position",
            (rs, i) -> {
              String occ = rs.getString("occupation_code");
              return new WorkExperienceEntry(
                  new ExperienceEntryId(uuid(rs, "id")),
                  rs.getString("company"),
                  occ == null ? null : new OccupationCode(occ),
                  rs.getString("role_title"),
                  yearMonth(rs, "from_month"),
                  yearMonth(rs, "to_month"));
            });
    List<SkillEntry> skills =
        children(
            "skill_entry",
            id,
            "position",
            (rs, i) ->
                new SkillEntry(
                    new SkillEntryId(uuid(rs, "id")),
                    new SkillCode(rs.getString("skill_code")),
                    SkillImportance.valueOf(rs.getString("importance")),
                    SkillType.valueOf(rs.getString("skill_type")),
                    SkillSource.valueOf(rs.getString("source")),
                    rs.getBoolean("retired_flag")));
    List<TrainingEntry> training =
        children(
            "training_entry",
            id,
            "position",
            (rs, i) -> {
              String code = rs.getString("training_program_code");
              return new TrainingEntry(
                  new TrainingEntryId(uuid(rs, "id")),
                  code == null ? null : new TrainingProgramCode(code),
                  rs.getString("title"),
                  rs.getString("issuer"),
                  date(rs, "training_date"));
            });
    List<SocialLink> links =
        children(
            "social_link",
            id,
            "position",
            (rs, i) -> new SocialLink(rs.getString("label"), URI.create(rs.getString("url"))));
    List<Resume> resumes =
        children(
            "resume",
            id,
            "uploaded_at, id",
            (rs, i) ->
                new Resume(
                    new ResumeId(uuid(rs, "id")),
                    new DocumentId(uuid(rs, "document_id")),
                    ResumeFileType.valueOf(rs.getString("file_type")),
                    instant(rs, "uploaded_at"),
                    rs.getBoolean("is_current")));
    List<ProfileSuggestion> suggestions =
        children(
            "profile_suggestion",
            id,
            "position",
            (rs, i) ->
                new ProfileSuggestion(
                    uuid(rs, "field_id"),
                    new ResumeId(uuid(rs, "resume_id")),
                    uuid(rs, "parsed_resume_id"),
                    rs.getString("section"),
                    rs.getString("raw_value"),
                    rs.getString("normalized_value"),
                    rs.getShort("confidence"),
                    rs.getBoolean("needs_review")));
    List<ParseDecision> decisions =
        children(
            "parse_decision",
            id,
            "decided_at, field_id",
            (rs, i) ->
                new ParseDecision(
                    uuid(rs, "field_id"),
                    new ResumeId(uuid(rs, "resume_id")),
                    ParseDecisionType.valueOf(rs.getString("decision")),
                    rs.getString("corrected_value"),
                    instant(rs, "decided_at")));
    List<SupplementaryDocument> documents =
        children(
            "supplementary_document",
            id,
            "position",
            (rs, i) ->
                new SupplementaryDocument(
                    new DocumentId(uuid(rs, "document_id")),
                    rs.getString("display_name"),
                    instant(rs, "uploaded_at")));
    return JobSeeker.restore(
        new JobSeeker.Snapshot(
            p.id(),
            p.accountStatus(),
            p.name(),
            p.contact(),
            p.gender(),
            p.preferredLanguage(),
            p.onboardingLevel(),
            p.registeredAt(),
            education,
            experience,
            skills,
            training,
            p.recentSalary(),
            p.currentAddress(),
            p.permanentAddress(),
            links,
            p.bio(),
            p.personalStatement(),
            p.preferences(),
            p.visibility(),
            p.behaviorConsent(),
            p.publicProfileLink(),
            p.publicFields(),
            new ArrayList<>(resumes),
            suggestions,
            decisions,
            p.parseFailed(),
            documents,
            p.deactivation(),
            p.nudgesDismissedAt(),
            p.deletedAt()),
        row.version());
  }
}
