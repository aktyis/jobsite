package org.jobsite.cvjobanalysis.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ExtractedFieldId;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.NormalizedSkill;
import org.jobsite.cvjobanalysis.domain.model.NormalizedValue;
import org.jobsite.cvjobanalysis.domain.model.ParseFailureReason;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.policy.FieldConfidenceCombiner;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.service.CandidateField;
import org.jobsite.cvjobanalysis.domain.service.ParseOutcome;
import org.jobsite.cvjobanalysis.domain.service.ResumeParser;
import org.jobsite.cvjobanalysis.domain.service.SkillNormalizer;

/**
 * #3: parses one CV once; unavailable dependencies are retried, everything else is final.
 *
 * <p>Accepted Phase 1 limit (Q-BC09-P05, P10): the seeker lock is taken before the text extraction,
 * so it, and one pooled connection, are held for the whole extraction (OCR up to 60 s). Other
 * events of the same seeker (#4, #5, #8, #48) wait behind it; the inbox claim of this handler must
 * outlast it. Phase 5: extract before the transaction and lock only for the write.
 */
public final class ParseResumeHandler implements CommandHandler<ParseResume, Void> {

  private final CommandDependencies d;
  private final PurgeGuard guard;
  private final ResumeParser parser;
  private final SkillNormalizer normalizer;
  private final FieldConfidenceCombiner combiner = new FieldConfidenceCombiner();

  public ParseResumeHandler(CommandDependencies deps, PurgeGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.parser = new ResumeParser(deps.languageModel());
    this.normalizer = new SkillNormalizer(deps.taxonomy(), deps.similarity());
  }

  @Override
  public Class<ParseResume> commandType() {
    return ParseResume.class;
  }

  @Override
  public Result<Void> handle(ParseResume c) {
    if (guard.blocks(c.jobSeekerId(), "ParseResume")) {
      return Result.success();
    }
    if (d.parsedResumes().findByResumeId(c.resumeId()).isPresent()) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    ParsedResume p =
        ParsedResume.request(
            ParsedResumeId.newId(d.ids()),
            c.resumeId(),
            c.jobSeekerId(),
            c.documentId(),
            c.fileType(),
            now);
    if (p.status() == org.jobsite.cvjobanalysis.domain.model.ParseStatus.REQUESTED) {
      Result<Void> done = extractAndParse(p, c, now);
      if (done.isFailure()) {
        return done;
      }
    }
    d.parsedResumes().save(p);
    Events.publish(d.events(), p);
    return Result.success();
  }

  private Result<Void> extractAndParse(ParsedResume p, ParseResume c, Instant now) {
    Result<Void> started = p.startExtraction(now);
    if (started.isFailure()) {
      return started;
    }
    Result<ExtractedText> text = d.textExtractor().extract(c.documentId());
    if (text.isFailure()) {
      if (text.error().kind() == ErrorKind.UNAVAILABLE) {
        return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
      }
      return p.fail(ParseFailureReason.UNSUPPORTED_FILE, now);
    }
    if (text.value().text().isBlank()) {
      return p.fail(ParseFailureReason.NO_TEXT, now);
    }
    Result<ParseOutcome> parsed = parser.parse(text.value());
    if (parsed.isFailure()) {
      if (parsed.error().kind() == ErrorKind.UNAVAILABLE) {
        return Result.failure(parsed.error());
      }
      return p.fail(ParseFailureReason.PARSER_ERROR, now);
    }
    ParseOutcome outcome = parsed.value();
    if (outcome.dominantLanguage() == null) {
      return p.fail(ParseFailureReason.LANGUAGE_UNSUPPORTED, now);
    }
    ConfidencePolicy policy = d.settings().currentConfidencePolicy();
    for (CandidateField f : outcome.fields()) {
      Optional<NormalizationResult> n =
          f.mention() == null ? Optional.empty() : normalizer.normalize(f.mention());
      ConfidenceScore confidence = combiner.combine(f.parserConfidence(), n);
      NormalizedValue value =
          n.<NormalizedValue>map(r -> new NormalizedSkill(r.code())).orElse(null);
      Result<ExtractedFieldId> added =
          p.addField(
              ExtractedFieldId.newId(d.ids()),
              f.section(),
              f.rawValue(),
              value,
              confidence,
              policy.lowConfidenceThreshold());
      if (added.isFailure()) {
        return Result.failure(added.error());
      }
    }
    return p.complete(outcome.dominantLanguage(), d.taxonomy().currentVersion(), now);
  }
}
