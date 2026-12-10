package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.CompleteOnboardingLevelCommand;
import org.jobsite.jobseekerprofile.application.command.CorrectedField;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesCommand;
import org.jobsite.jobseekerprofile.application.command.UploadResumeCommand;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.integration.support.ItSections;
import org.jobsite.jobseekerprofile.integration.support.JobSeekerProfileIntegrationTest;
import org.jobsite.jobseekerprofile.integration.support.StubDocumentStore;
import org.jobsite.jobseekerprofile.integration.support.StubTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slices S4 and S9 — the full {@code JobSeeker} round trip through JPA (entries, jsonb preferences
 * and public fields, suggestions and parse decisions) and {@code SeekerProfileReader} against the
 * database (T-BC04-I02, I09).
 */
class ProfilePersistenceIT extends JobSeekerProfileIntegrationTest {

  private static final ModuleId CVA = new ModuleId("cv-job-analysis");
  private static final String RESUME_PARSED_HANDLER = "job-seeker-profile.ResumeParsedHandler";

  private MyProfileDto profile(JobSeekerId id) {
    return assertSuccess(queryBus.ask(new GetMyProfileQuery(id)));
  }

  private ResumeId upload(JobSeekerId id) {
    byte[] content = "%PDF-1.4 cv".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    return assertSuccess(
        commandBus.send(
            new UploadResumeCommand(
                id,
                "cv.pdf",
                StubDocumentStore.PDF,
                content.length,
                new ByteArrayInputStream(content))));
  }

  /** A seeker with every section, preferences, consent, a public link and 2 decided suggestions. */
  private record Seeded(JobSeekerId id, ResumeId resume, UUID accepted, UUID corrected) {}

  private Seeded givenFullProfile() {
    JobSeekerId id = givenActiveSeeker();
    givenSection(id, ProfileSection.EDUCATION, ItSections.education("Birzeit University"));
    givenSection(
        id, ProfileSection.EXPERIENCE, ItSections.experience("Acme", StubTaxonomyReader.DEVELOPER));
    givenSection(id, ProfileSection.SKILLS, ItSections.skills(StubTaxonomyReader.JAVA));
    givenSection(
        id, ProfileSection.TRAINING, ItSections.training(StubTaxonomyReader.FORKLIFT, "Forklift"));
    givenSection(id, ProfileSection.RECENT_SALARY, ItSections.salary("4500.50"));
    givenSection(id, ProfileSection.ADDRESSES, ItSections.addresses("RAMALLAH"));
    givenSection(
        id,
        ProfileSection.SOCIAL_AND_BIO,
        ItSections.socialAndBio("https://www.linkedin.com/in/lina"));
    assertSuccess(commandBus.send(new CompleteOnboardingLevelCommand(id, OnboardingLevel.LEVEL_2)));
    assertSuccess(
        commandBus.send(
            new SetJobPreferencesCommand(
                id,
                new JobPreference(
                    Set.of(ContractType.FULL_TIME),
                    Set.of("IT"),
                    Set.of(new Location("RAMALLAH", null)),
                    new SalaryRange(
                        new BigDecimal("3000"),
                        new BigDecimal("6000"),
                        Currency.getInstance("ILS")),
                    Set.of(WorkArrangement.HYBRID)))));
    assertSuccess(commandBus.send(new ChangeBehaviorConsentCommand(id, true)));
    assertSuccess(
        commandBus.send(
            new EnablePublicProfileLinkCommand(id, Set.of(PublicField.NAME, PublicField.SKILLS))));

    ResumeId resume = upload(id);
    UUID parsed = UUID.randomUUID();
    UUID f1 = UUID.randomUUID();
    UUID f2 = UUID.randomUUID();
    UUID f3 = UUID.randomUUID();
    parsedResumeReader.givenFields(
        parsed,
        List.of(
            new ExtractedFieldView(f1, "SKILL", "sql", StubTaxonomyReader.SQL, 91, false),
            new ExtractedFieldView(f2, "SKILL", "jav", "SK-JAV", 52, true),
            new ExtractedFieldView(f3, "SKILL", "cobol", StubTaxonomyReader.COBOL, 30, true)));
    var envelope =
        deliver(
            CVA,
            new ResumeParsed(
                id, resume.value(), parsed, Language.EN, new TaxonomyVersion(1), 3, 2));
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope.eventId(), RESUME_PARSED_HANDLER)));
    assertSuccess(
        commandBus.send(
            new ApplyParseSuggestionsCommand(
                id,
                List.of(f1),
                List.of(new CorrectedField(f2, StubTaxonomyReader.JAVA)),
                List.of())));
    return new Seeded(id, resume, f1, f2);
  }

  @Test
  @DisplayName(
      "T-BC04-I02 save + load of a JobSeeker with all entries, jsonb preferences, public fields, pending suggestion and parse decisions round-trips equal")
  void roundTrip() {
    Seeded s = givenFullProfile();

    MyProfileDto p = profile(s.id());

    assertThat(String.valueOf(p.onboardingLevel())).isEqualTo("LEVEL_2");
    assertThat(p.education())
        .extracting(e -> e.institution())
        .containsExactly("Birzeit University");
    assertThat(p.experience())
        .extracting(e -> e.company(), e -> e.occupationCode())
        .containsExactly(tuple("Acme", StubTaxonomyReader.DEVELOPER));
    assertThat(p.skills())
        .extracting(k -> k.skillCode())
        .containsExactlyInAnyOrder(StubTaxonomyReader.JAVA, StubTaxonomyReader.SQL);
    assertThat(p.training()).extracting(t -> t.title()).containsExactly("Forklift");
    assertThat(p.recentSalary().amount()).isEqualByComparingTo("4500.50");
    assertThat(p.currentAddress().governorate()).isEqualTo("RAMALLAH");
    assertThat(p.permanentAddress().governorate()).isEqualTo("NABLUS");
    assertThat(p.socialLinks())
        .extracting(l -> l.url())
        .containsExactly("https://www.linkedin.com/in/lina");
    assertThat(p.behaviorConsentGiven()).isTrue();
    assertThat(p.publicLinkActive()).isTrue();
    assertThat(p.pendingSuggestions())
        .singleElement()
        .satisfies(x -> {
          assertThat(x.confidence()).isEqualTo(30);
          assertThat(x.needsReview()).isTrue();
        });
    assertThat(profileReader.findParseDecisions(s.id(), s.resume().value()))
        .containsExactlyInAnyOrder(
            new ParseDecisionDto(s.accepted(), "ACCEPTED", null),
            new ParseDecisionDto(s.corrected(), "CORRECTED", StubTaxonomyReader.JAVA));

    Map<String, Object> row =
        jdbc.sql(
                "SELECT preferences::text AS preferences, public_fields::text AS public_fields,"
                    + " public_link_token, behavior_consent_given"
                    + " FROM job_seeker_profile.job_seeker WHERE id = :id")
            .param("id", s.id().value())
            .query()
            .singleRow();
    assertThat((String) row.get("preferences"))
        .contains("IT")
        .contains("HYBRID")
        .contains("RAMALLAH");
    assertThat((String) row.get("public_fields")).contains("NAME").contains("SKILLS");
    assertThat(row.get("public_link_token")).isNotNull();
    assertThat(row.get("behavior_consent_given")).isEqualTo(true);
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.parse_decision WHERE job_seeker_id = ?",
                s.id().value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC04-I09 AC-BC04-49 SeekerProfileReader against the DB: confirmed data only, profileRevision = job_seeker.version, currentResumeDocumentId = resume WHERE is_current")
  void readerAgainstDatabase() {
    Seeded s = givenFullProfile();
    ResumeId second = upload(s.id());

    ConfirmedSeekerProfile profile = profileReader.findConfirmedProfile(s.id()).orElseThrow();

    long version =
        jdbc.sql("SELECT version FROM job_seeker_profile.job_seeker WHERE id = :id")
            .param("id", s.id().value())
            .query(Long.class)
            .single();
    UUID currentDocument =
        jdbc.sql(
                "SELECT document_id FROM job_seeker_profile.resume"
                    + " WHERE job_seeker_id = :id AND is_current")
            .param("id", s.id().value())
            .query(UUID.class)
            .single();
    assertThat(profile.profileRevision()).isEqualTo(version);
    assertThat(profile.currentResumeDocumentId()).isEqualTo(new DocumentId(currentDocument));
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.resume WHERE job_seeker_id = ?",
                s.id().value()))
        .as("the replaced resume row is kept, not current (Q-BC04-PL-07)")
        .isEqualTo(2);
    assertThat(profile.eligibleForMatching()).isTrue();
    assertThat(profile.skills())
        .extracting(k -> k.skillCode())
        .containsExactlyInAnyOrder(StubTaxonomyReader.JAVA, StubTaxonomyReader.SQL);
    assertThat(String.valueOf(profile))
        .doesNotContain("Lina")
        .doesNotContain("Haddad")
        .doesNotContain("@example.ps")
        .doesNotContain("cobol");
    assertThat(profileReader.findParseDecisions(s.id(), second.value()))
        .as("decisions belong to the replaced resume only")
        .isEmpty();
  }
}
