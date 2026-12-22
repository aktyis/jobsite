package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.ExtractedField;
import org.jobsite.cvjobanalysis.domain.model.ExtractedFieldId;
import org.jobsite.cvjobanalysis.domain.model.FieldCorrection;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.NormalizedSkill;
import org.jobsite.cvjobanalysis.domain.model.NormalizedValue;
import org.jobsite.cvjobanalysis.domain.model.ParseFailureReason;
import org.jobsite.cvjobanalysis.domain.model.ParseStatus;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.jobsite.cvjobanalysis.domain.model.ResumeFileType;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.model.ReviewState;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Plain-SQL repository of {@link ParsedResume} (P3-JDBC): optimistic lock on {@code version}. */
public final class JdbcParsedResumeRepository implements ParsedResumeRepository {

  private static final String COLUMNS =
      "id, resume_id, job_seeker_id, document_id, file_type, status, detected_language,"
          + " taxonomy_version, failure_reason, requested_at, completed_at, version";

  private final JdbcClient jdbc;

  public JdbcParsedResumeRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<ParsedResume> findById(ParsedResumeId id) {
    return load("WHERE id = :key", id.value());
  }

  @Override
  public Optional<ParsedResume> findByResumeId(ResumeId resumeId) {
    return load("WHERE resume_id = :key", resumeId.value());
  }

  private Optional<ParsedResume> load(String where, UUID key) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + T + "parsed_resume " + where)
        .param("key", key)
        .query((rs, n) -> {
          UUID id = rs.getObject("id", UUID.class);
          String language = rs.getString("detected_language");
          long taxonomy = rs.getLong("taxonomy_version");
          boolean noTaxonomy = rs.wasNull();
          String type = rs.getString("file_type");
          String reason = rs.getString("failure_reason");
          return ParsedResume.restore(
              new ParsedResumeId(id),
              new ResumeId(rs.getObject("resume_id", UUID.class)),
              new JobSeekerId(rs.getObject("job_seeker_id", UUID.class)),
              new DocumentId(rs.getObject("document_id", UUID.class)),
              type == null ? null : ResumeFileType.valueOf(type),
              ParseStatus.valueOf(rs.getString("status")),
              language == null ? null : Language.valueOf(language),
              noTaxonomy ? null : new TaxonomyVersion(taxonomy),
              reason == null ? null : ParseFailureReason.valueOf(reason),
              Sql.instant(rs, "requested_at"),
              Sql.instant(rs, "completed_at"),
              rs.getLong("version"),
              fields(id));
        })
        .optional();
  }

  private List<ExtractedField> fields(UUID parsedResumeId) {
    return jdbc.sql(
            "SELECT id, ordinal, section, raw_value, normalized_skill_code, confidence, needs_review,"
                + " review_state, corrected_value, decided_at FROM "
                + T
                + "extracted_field WHERE parsed_resume_id = :p ORDER BY ordinal")
        .param("p", parsedResumeId)
        .query((rs, n) -> {
          String code = rs.getString("normalized_skill_code");
          NormalizedValue value = code == null ? null : new NormalizedSkill(new SkillCode(code));
          String corrected = rs.getString("corrected_value");
          var decidedAt = Sql.instant(rs, "decided_at");
          return ExtractedField.restore(
              new ExtractedFieldId(rs.getObject("id", UUID.class)),
              rs.getInt("ordinal"),
              FieldSection.valueOf(rs.getString("section")),
              rs.getString("raw_value"),
              value,
              new ConfidenceScore(rs.getInt("confidence")),
              rs.getBoolean("needs_review"),
              ReviewState.valueOf(rs.getString("review_state")),
              corrected == null ? null : new FieldCorrection(corrected, decidedAt),
              decidedAt);
        })
        .list();
  }

  @Override
  public void save(ParsedResume p) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "parsed_resume SET file_type = :fileType, status = :status,"
                    + " detected_language = :language, taxonomy_version = :taxonomy,"
                    + " failure_reason = :reason, completed_at = :completedAt,"
                    + " version = version + 1 WHERE id = :id AND version = :expected")
            .params(common(p))
            .param("expected", p.version())
            .update();
    if (updated == 0) {
      boolean exists =
          jdbc.sql("SELECT count(*) FROM " + T + "parsed_resume WHERE id = :id")
                  .param("id", p.id().value())
                  .query(Long.class)
                  .single()
              > 0;
      if (exists) {
        throw new OptimisticLockingFailureException(
            "parsed_resume " + p.id() + " changed concurrently");
      }
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "parsed_resume (id, resume_id, job_seeker_id, document_id, file_type, status,"
                  + " detected_language, taxonomy_version, failure_reason, requested_at,"
                  + " completed_at, version) VALUES (:id, :resumeId, :seeker, :document,"
                  + " :fileType, :status, :language, :taxonomy, :reason, :requestedAt,"
                  + " :completedAt, 0)")
          .params(common(p))
          .param("resumeId", p.resumeId().value())
          .param("seeker", p.jobSeekerId().value())
          .param("document", p.documentId().value())
          .param("requestedAt", Sql.ts(p.requestedAt()))
          .update();
    }
    jdbc.sql("DELETE FROM " + T + "extracted_field WHERE parsed_resume_id = :p")
        .param("p", p.id().value())
        .update();
    for (ExtractedField f : p.extractedFields()) {
      String code = f.normalizedValue() instanceof NormalizedSkill s ? s.code().value() : null;
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "extracted_field (id, parsed_resume_id, ordinal, section, raw_value,"
                  + " normalized_skill_code, confidence, needs_review, review_state,"
                  + " corrected_value, decided_at) VALUES (:id, :p, :ordinal, :section, :raw,"
                  + " :code, :confidence, :needsReview, :state, :corrected, :decidedAt)")
          .param("id", f.id().value())
          .param("p", p.id().value())
          .param("ordinal", f.ordinal())
          .param("section", f.section().name())
          .param("raw", f.rawValue())
          .param("code", code)
          .param("confidence", f.confidence().value())
          .param("needsReview", f.needsReview())
          .param("state", f.reviewState().name())
          .param("corrected", f.correction() == null ? null : f.correction().correctedValue())
          .param("decidedAt", Sql.ts(f.decidedAt()))
          .update();
    }
  }

  private static java.util.Map<String, Object> common(ParsedResume p) {
    java.util.Map<String, Object> m = new java.util.HashMap<>();
    m.put("id", p.id().value());
    m.put("fileType", p.fileType() == null ? null : p.fileType().name());
    m.put("status", p.status().name());
    m.put("language", p.detectedLanguage() == null ? null : p.detectedLanguage().name());
    m.put("taxonomy", p.taxonomyVersion() == null ? null : p.taxonomyVersion().value());
    m.put("reason", p.failureReason() == null ? null : p.failureReason().name());
    m.put("completedAt", Sql.ts(p.completedAt()));
    return m;
  }

  @Override
  public int deleteAllForSeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "parsed_resume WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .update();
  }
}
