package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness.Cv;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ParseFailureReason;
import org.jobsite.cvjobanalysis.domain.model.ParseStatus;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1: {@code OnResumeUploaded} (#3) -> {@code ParseResume} -> #10 / #11 (AC-BC09-01, 02, 03,
 * 05, 06, 26 as far as the handler is concerned).
 */
@Tag("BC-09")
class ParseResumeAcceptanceTest {

  private static final String PERSON = "Layla Haddad";
  private static final String EDUCATION = "BSc Accounting, Birzeit University";
  private static final String JOB = "Accountant at Acme 2019-2023";

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seeker = h.newSeeker();

  private Cv englishCv() {
    return h.givenCv(
        Language.EN,
        mention(FieldSection.PERSONAL, PERSON, 90),
        mention(FieldSection.EDUCATION, EDUCATION, 85),
        mention(FieldSection.EXPERIENCE, JOB, 85),
        mention(FieldSection.SKILL, "Excel", 85),
        mention(FieldSection.SKILL, "Bookkeeping", 65));
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-01 AC-BC09-06 AC-BC09-22 a PDF CV is parsed once: PARSED, one #10 with counts and ids only")
  void parsesAnEnglishCv() {
    Cv cv = englishCv();

    assertSuccess(h.upload(seeker, cv));

    ParsedResume p = h.parsed(cv);
    assertThat(p.status()).isEqualTo(ParseStatus.PARSED);
    assertThat(p.detectedLanguage()).isEqualTo(Language.EN);
    List<ResumeParsed> parsed = h.published(ResumeParsed.class);
    assertThat(parsed).hasSize(1);
    ResumeParsed e = parsed.get(0);
    assertThat(e.jobSeekerId()).isEqualTo(seeker);
    assertThat(e.resumeId()).isEqualTo(cv.resumeId());
    assertThat(e.parsedResumeId()).isEqualTo(p.id().value());
    assertThat(e.detectedLanguage()).isEqualTo(Language.EN);
    assertThat(e.taxonomyVersion()).isEqualTo(h.taxonomy.currentVersion());
    assertThat(e.fieldCount()).isEqualTo(5);
    assertThat(e.needsReviewCount()).isEqualTo(1);
    assertThat(e.aggregateId()).isEqualTo(seeker.toString());
    assertThat(h.published(ResumeParsingFailed.class)).isEmpty();
    assertThat(h.events.events()).hasSize(1);
    for (String value : List.of(PERSON, EDUCATION, JOB, "Excel", "Bookkeeping")) {
      assertThat(e.toString()).as("event text").doesNotContain(value);
    }
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-01 every section present in the CV is returned, in the order found")
  void sectionsInOrdinalOrder() {
    Cv cv = englishCv();
    h.upload(seeker, cv);

    List<ExtractedFieldView> fields = h.fields(h.parsed(cv).id());

    assertThat(fields)
        .extracting(ExtractedFieldView::section)
        .containsExactly("PERSONAL", "EDUCATION", "EXPERIENCE", "SKILL", "SKILL");
    assertThat(fields).extracting(ExtractedFieldView::rawValue).contains(PERSON, EDUCATION, JOB);
    assertThat(fields).extracting(ExtractedFieldView::fieldId).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-03 AC-BC09-26 a SKILL that matches a label or synonym carries the active code, the same input always the same code")
  void skillsAreNormalized() {
    Cv first = englishCv();
    Cv second = englishCv();
    h.upload(seeker, first);
    h.upload(h.newSeeker(), second);

    for (Cv cv : List.of(first, second)) {
      List<ExtractedFieldView> skills =
          h.fields(h.parsed(cv).id()).stream().filter(f -> f.section().equals("SKILL")).toList();
      assertThat(skills)
          .extracting(ExtractedFieldView::normalizedValue)
          .containsExactly(Codes.EXCEL.value(), Codes.ACCOUNTING.value());
      assertThat(skills).extracting(ExtractedFieldView::confidence).containsExactly(85, 65);
    }
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-03 a SKILL without a taxonomy match stays visible with its parser confidence and no code")
  void unmatchedSkillKeepsParserConfidence() {
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.SKILL, "Quantum Basket Weaving", 85));
    h.upload(seeker, cv);

    ExtractedFieldView f = h.fields(h.parsed(cv).id()).get(0);

    assertThat(f.normalizedValue()).isNull();
    assertThat(f.confidence()).isEqualTo(85);
    assertThat(f.rawValue()).isEqualTo("Quantum Basket Weaving");
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-26 a fuzzy skill match is capped at 79 (XR-48) and a distant one gives no code")
  void fuzzyMatchIsCapped() {
    // default threshold is 70, so 79 is not low; raise it to 85 so the capped match is flagged
    assertSuccess(h.settingChanged(CvJobAnalysisHarness.THRESHOLD_KEY, "85"));
    Cv cv =
        h.givenCv(
            Language.EN,
            mention(FieldSection.SKILL, "Excell", 95),
            mention(FieldSection.SKILL, "Zzzzzzzz", 95));
    h.upload(seeker, cv);

    List<ExtractedFieldView> f = h.fields(h.parsed(cv).id());

    assertThat(f.get(0).normalizedValue()).isEqualTo(Codes.EXCEL.value());
    assertThat(f.get(0).confidence()).isEqualTo(79);
    assertThat(f.get(0).needsReview()).isTrue();
    assertThat(f.get(1).normalizedValue()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC09-A02 INV-BC09-08 the same resume delivered twice (new eventId) is parsed once")
  void redeliveryDoesNotParseTwice() {
    Cv cv = englishCv();
    assertSuccess(h.upload(seeker, cv));

    Result<Void> second = h.upload(seeker, cv);

    assertSuccess(second);
    assertThat(h.published(ResumeParsed.class)).hasSize(1);
    assertThat(h.parsedResumes.all()).hasSize(1);
    assertThat(h.extractor.calls()).as("extractor called once").isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A02 INV-BC09-08 a FAILED parse is also final: a redelivery neither retries nor publishes again")
  void failedParseIsFinal() {
    Cv cv = h.givenCv(null, mention(FieldSection.SKILL, "Excel", 85));
    assertSuccess(h.upload(seeker, cv));

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.published(ResumeParsingFailed.class)).hasSize(1);
    assertThat(h.extractor.calls()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A03 AC-BC09-05 an unavailable extractor is retried, not failed: Failure(UNAVAILABLE), nothing saved, no event")
  void unavailableExtractorIsRetried() {
    Cv cv = englishCv();
    h.extractor.unavailable(cv.document());

    Result<Void> r = h.upload(seeker, cv);

    assertFailure(r, "CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE", ErrorKind.UNAVAILABLE);
    assertThat(h.parsedResumes.all()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A03 once the extractor is back the same resume is parsed (the failed attempt left nothing behind)")
  void retryAfterRecovery() {
    Cv cv = englishCv();
    h.extractor.unavailable(cv.document());
    h.upload(seeker, cv);
    h.extractor.text(cv.document(), "Curriculum vitae " + cv.marker());

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.parsed(cv).status()).isEqualTo(ParseStatus.PARSED);
    assertThat(h.published(ResumeParsed.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A04 AC-BC09-05 US-10 AC5 an unsupported format ends FAILED(UNSUPPORTED_FILE) and publishes #11")
  void unsupportedFormat() {
    Cv cv = englishCv();
    h.extractor.unsupported(cv.document());

    assertSuccess(h.upload(seeker, cv));

    ParsedResume p = h.parsed(cv);
    assertThat(p.status()).isEqualTo(ParseStatus.FAILED);
    assertThat(p.failureReason()).isEqualTo(ParseFailureReason.UNSUPPORTED_FILE);
    assertThat(p.extractedFields()).isEmpty();
    List<ResumeParsingFailed> failed = h.published(ResumeParsingFailed.class);
    assertThat(failed).hasSize(1);
    assertThat(failed.get(0).reason()).isEqualTo("UNSUPPORTED_FILE");
    assertThat(failed.get(0).jobSeekerId()).isEqualTo(seeker);
    assertThat(failed.get(0).resumeId()).isEqualTo(cv.resumeId());
    assertThat(failed.get(0).parsedResumeId()).isEqualTo(p.id().value());
    assertThat(h.published(ResumeParsed.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A04 INV-BC09-03 an unknown file type in #3 fails at once without calling the extractor")
  void unknownFileTypeFailsWithoutExtraction() {
    Cv cv = englishCv();

    assertSuccess(
        h.deliver(CvJobAnalysisHarness.ON_RESUME_UPLOADED, h.resumeUploaded(seeker, cv, "exe")));

    assertThat(h.parsed(cv).failureReason()).isEqualTo(ParseFailureReason.UNSUPPORTED_FILE);
    assertThat(h.extractor.calls()).isZero();
    assertThat(h.published(ResumeParsingFailed.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A04 AC-BC09-01 the file type of #3 is read case-insensitively (PDF, DOCX, TXT)")
  void fileTypesAreCaseInsensitive() {
    for (String type : List.of("PDF", "docx", "Txt")) {
      Cv cv = englishCv();

      assertSuccess(
          h.deliver(
              CvJobAnalysisHarness.ON_RESUME_UPLOADED, h.resumeUploaded(h.newSeeker(), cv, type)));

      assertThat(h.parsed(cv).status()).as(type).isEqualTo(ParseStatus.PARSED);
    }
  }

  @Test
  @DisplayName("T-BC09-A05 AC-BC09-05 a CV without text ends FAILED(NO_TEXT) and publishes #11")
  void blankText() {
    Cv cv = englishCv();
    h.extractor.text(cv.document(), "  \n\t ");

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.parsed(cv).failureReason()).isEqualTo(ParseFailureReason.NO_TEXT);
    assertThat(h.published(ResumeParsingFailed.class))
        .singleElement()
        .extracting(ResumeParsingFailed::reason)
        .isEqualTo("NO_TEXT");
  }

  @Test
  @DisplayName("T-BC09-A05 AC-BC09-05 a parse that finds no field ends FAILED(NO_FIELDS_EXTRACTED)")
  void noFieldFound() {
    Cv cv = h.givenCv(Language.EN);

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.parsed(cv).failureReason()).isEqualTo(ParseFailureReason.NO_FIELDS_EXTRACTED);
    assertThat(h.published(ResumeParsingFailed.class))
        .singleElement()
        .extracting(ResumeParsingFailed::reason)
        .isEqualTo("NO_FIELDS_EXTRACTED");
  }

  @Test
  @DisplayName(
      "T-BC09-A05 a language model that is down is retried: Failure(UNAVAILABLE), nothing saved")
  void languageModelUnavailable() {
    Cv cv = englishCv();
    h.languageModel.unavailableWhenContains(cv.marker());

    Result<Void> r = h.upload(seeker, cv);

    assertFailure(r, "CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE", ErrorKind.UNAVAILABLE);
    assertThat(h.parsedResumes.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A06 AC-BC09-02 INV-BC09-20 a French CV (neither Arabic nor English dominant) ends FAILED(LANGUAGE_UNSUPPORTED)")
  void frenchCv() {
    Cv cv = h.givenCv(null, mention(FieldSection.SKILL, "Excel", 85));

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.parsed(cv).failureReason()).isEqualTo(ParseFailureReason.LANGUAGE_UNSUPPORTED);
    assertThat(h.published(ResumeParsingFailed.class))
        .singleElement()
        .extracting(ResumeParsingFailed::reason)
        .isEqualTo("LANGUAGE_UNSUPPORTED");
    assertThat(h.published(ResumeParsed.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A07 AC-BC09-02 AC-BC09-03 an Arabic CV is parsed: #10 detectedLanguage AR, skills normalized through the Arabic labels")
  void arabicCv() {
    Cv cv =
        h.givenCv(
            Language.AR,
            mention(FieldSection.PERSONAL, "ليلى حداد", 90),
            mention(FieldSection.SKILL, "محاسبة", 85),
            mention(FieldSection.SKILL, "إكسل", 85));

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.lastResumeParsed().detectedLanguage()).isEqualTo(Language.AR);
    assertThat(h.parsed(cv).detectedLanguage()).isEqualTo(Language.AR);
    List<ExtractedFieldView> fields = h.fields(h.parsed(cv).id());
    assertThat(fields)
        .extracting(ExtractedFieldView::normalizedValue)
        .containsExactly(null, Codes.ACCOUNTING.value(), Codes.EXCEL.value());
    assertThat(fields.get(0).rawValue()).isEqualTo("ليلى حداد");
  }

  @Test
  @DisplayName(
      "T-BC09-A07 AC-BC09-02 a mixed CV is classified by its dominant language; an English label found in an Arabic CV is a cross-language match")
  void crossLanguageSkill() {
    Cv cv = h.givenCv(Language.AR, mention(FieldSection.SKILL, "Excel", 95));

    assertSuccess(h.upload(seeker, cv));

    ExtractedFieldView f = h.fields(h.parsed(cv).id()).get(0);
    assertThat(f.normalizedValue()).isEqualTo(Codes.EXCEL.value());
    assertThat(f.confidence()).as("cross-language match band 80").isEqualTo(80);
  }

  @Test
  @DisplayName("T-BC09-A01 retired skill codes are never returned by the normalizer (INV-BC09-22)")
  void retiredSkillIsNotNormalized() {
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.SKILL, "Legacy Tool", 95));

    assertSuccess(h.upload(seeker, cv));

    assertThat(h.fields(h.parsed(cv).id()).get(0).normalizedValue()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-26 U18 an exact label match has band 100: a parser confidence of 95 stays 95")
  void exactBandIsHundred() {
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.SKILL, "Excel", 95));

    assertSuccess(h.upload(seeker, cv));

    ExtractedFieldView f = h.fields(h.parsed(cv).id()).get(0);
    assertThat(f.normalizedValue()).isEqualTo(Codes.EXCEL.value());
    assertThat(f.confidence()).isEqualTo(95);
  }

  @Test
  @DisplayName(
      "T-BC09-A01 AC-BC09-26 U18 a synonym match has band 90: a parser confidence of 95 becomes 90")
  void synonymBandIsNinety() {
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.SKILL, "MS Excel", 95));

    assertSuccess(h.upload(seeker, cv));

    ExtractedFieldView f = h.fields(h.parsed(cv).id()).get(0);
    assertThat(f.normalizedValue()).isEqualTo(Codes.EXCEL.value());
    assertThat(f.confidence()).isEqualTo(90);
  }
}
