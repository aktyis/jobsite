package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.junit.jupiter.api.Test;

/** T8: command preconditions checked before any write. */
class CommandPreconditionsTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final Fakes.Publisher events = new Fakes.Publisher();
  private final JobSeeker seeker = TestSeekers.active();

  CommandPreconditionsTest() {
    repository.add(seeker);
  }

  private static void invalid(Result<?> r) {
    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
  }

  @Test
  void editWithMissingOrMismatchedSectionIsInvalid() {
    EditProfileSectionHandler h =
        new EditProfileSectionHandler(
            new Seekers(repository),
            new SectionMapper(new Fakes.Taxonomy(), UUID::randomUUID),
            events);
    SectionData skills = new SectionData.Skills(List.of());
    invalid(h.handle(new EditProfileSectionCommand(seeker.id(), null, skills)));
    invalid(h.handle(new EditProfileSectionCommand(seeker.id(), ProfileSection.SKILLS, null)));
    invalid(h.handle(new EditProfileSectionCommand(seeker.id(), ProfileSection.EDUCATION, skills)));
    assertThat(repository.saves).isZero();
    assertThat(events.events).isEmpty();
    assertThat(
            h.handle(new EditProfileSectionCommand(seeker.id(), ProfileSection.SKILLS, skills))
                .isSuccess())
        .isTrue();
    assertThat(repository.saves).isEqualTo(1);
  }

  @Test
  void completingNoLevelIsInvalid() {
    invalid(
        new CompleteOnboardingLevelHandler(new Seekers(repository), events)
            .handle(new CompleteOnboardingLevelCommand(seeker.id(), null)));
    assertThat(events.events).isEmpty();
  }

  @Test
  void correctedFieldWithoutIdIsInvalid() {
    ApplyParseSuggestionsHandler h =
        new ApplyParseSuggestionsHandler(
            new Seekers(repository),
            new SectionMapper(new Fakes.Taxonomy(), UUID::randomUUID),
            events,
            Clock.systemUTC(),
            UUID::randomUUID);
    invalid(
        h.handle(
            new ApplyParseSuggestionsCommand(
                seeker.id(), null, List.of(new CorrectedField(null, "x")), null)));
    invalid(
        h.handle(
            new ApplyParseSuggestionsCommand(
                seeker.id(), null, java.util.Arrays.asList((CorrectedField) null), null)));
    assertThat(repository.saves).isZero();
  }

  private RegisterJobSeekerCommand register(String email, String mobile, char[] pw, Language lang) {
    return new RegisterJobSeekerCommand("Rana", "Odeh", email, mobile, pw, Gender.FEMALE, lang);
  }

  @Test
  void registrationNeedsAPasswordAndDefaultsTheLanguageToArabic() {
    Fakes.Identity identity = new Fakes.Identity();
    RegisterJobSeekerHandler h =
        new RegisterJobSeekerHandler(repository, identity, events, Clock.systemUTC());
    invalid(h.handle(register("r1@example.ps", "+970599000001", null, null)));
    invalid(h.handle(register("r1@example.ps", "+970599000001", new char[0], null)));
    assertThat(identity.languages).isEmpty();

    Result<JobSeekerId> ar =
        h.handle(register("r1@example.ps", "+970599000001", "pw".toCharArray(), null));
    Result<JobSeekerId> en =
        h.handle(register("r2@example.ps", "+970599000002", "pw".toCharArray(), Language.EN));

    assertThat(identity.languages).containsExactly(Language.AR, Language.EN);
    assertThat(repository.findById(ar.value()).orElseThrow().preferredLanguage())
        .isEqualTo(Language.AR);
    assertThat(repository.findById(en.value()).orElseThrow().preferredLanguage())
        .isEqualTo(Language.EN);
    assertThat(events.of(JobSeekerRegistered.class))
        .extracting(JobSeekerRegistered::preferredLanguage)
        .containsExactly(Language.AR, Language.EN);
  }

  @Test
  void publicUrlJoinsBaseAndToken() {
    assertThat(EnablePublicProfileLinkHandler.publicUrl(URI.create("https://x/"), "t"))
        .isEqualTo(URI.create("https://x/public-profiles/t"));
    assertThat(EnablePublicProfileLinkHandler.publicUrl(URI.create("https://x"), "t"))
        .isEqualTo(URI.create("https://x/public-profiles/t"));
  }
}
