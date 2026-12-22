package org.jobsite.jobseekerprofile.application.subscriber;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobseekerprofile.application.command.Fakes;
import org.jobsite.jobseekerprofile.application.command.InMemorySeekers;
import org.jobsite.jobseekerprofile.application.command.TestSeekers;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.ContactInfo;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.model.ResumeFileType;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.junit.jupiter.api.Test;

/** T1: the inbox handlers persist exactly when they change the seeker. */
class SubscriberSaveTest {

  private final InMemorySeekers repository = new InMemorySeekers();

  static <E extends IntegrationEvent> EventEnvelope<E> envelope(E payload) {
    return new EventEnvelope<>(
        UUID.randomUUID(),
        payload.getClass().getSimpleName(),
        1,
        TestSeekers.T0,
        "X",
        UUID.randomUUID().toString(),
        UUID.randomUUID(),
        null,
        payload);
  }

  private JobSeeker withResume() {
    JobSeeker s = TestSeekers.active();
    s.replaceResume(
        new Resume(
            new ResumeId(UUID.randomUUID()),
            new DocumentId(UUID.randomUUID()),
            ResumeFileType.PDF,
            TestSeekers.T0,
            false));
    repository.add(s);
    return s;
  }

  private static ResumeParsed parsed(JobSeeker s, UUID resumeId) {
    return new ResumeParsed(
        s.id(), resumeId, UUID.randomUUID(), Language.EN, new TaxonomyVersion(1), 1, 0);
  }

  @Test
  void activationIsSavedOnceAndRedeliveryWritesNothing() {
    JobSeeker s =
        JobSeeker.register(
            new JobSeekerId(UUID.randomUUID()),
            new org.jobsite.jobseekerprofile.domain.model.PersonName("Lina", "Haddad"),
            new ContactInfo(new EmailAddress("l@example.ps"), new MobileNumber("+970591234567")),
            Gender.FEMALE,
            Language.AR,
            TestSeekers.T0);
    repository.add(s);
    OnUserAccountActivated handler = new OnUserAccountActivated(repository);
    UserAccountActivated e =
        new UserAccountActivated(
            new UserAccountId(s.id().value()), AccountType.SEEKER, Instant.EPOCH);

    assertThat(handler.handle(envelope(e)).isSuccess()).isTrue();
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(repository.saves).isEqualTo(1);

    assertThat(handler.handle(envelope(e)).isSuccess()).isTrue();
    assertThat(repository.saves).isEqualTo(1);
  }

  @Test
  void parsedResumeIsSavedOnlyForTheCurrentResume() {
    JobSeeker s = withResume();
    Fakes.ParsedResumes source = new Fakes.ParsedResumes();
    source.answer =
        Result.success(
            List.of(new ExtractedField(UUID.randomUUID(), "SKILL", "Java", "JAVA", 90, false)));
    OnResumeParsed handler = new OnResumeParsed(repository, source);

    assertThat(handler.handle(envelope(parsed(s, UUID.randomUUID()))).isSuccess()).isTrue();
    assertThat(repository.saves).isZero();

    assertThat(handler.handle(envelope(parsed(s, s.currentResume().id().value()))).isSuccess())
        .isTrue();
    assertThat(repository.saves).isEqualTo(1);
    assertThat(s.pendingSuggestions()).hasSize(1);
  }

  @Test
  void anySourceFailureIsRetriedAsUnavailableWithItsCode() {
    JobSeeker s = withResume();
    Fakes.ParsedResumes source = new Fakes.ParsedResumes();
    OnResumeParsed handler = new OnResumeParsed(repository, source);
    for (Error err :
        List.of(
            Error.notFound("CVA_PARSED_RESUME_NOT_FOUND", "gone"),
            Error.validation("CVA_BAD", "bad"),
            Error.unavailable("CVA_DOWN", "down"))) {
      source.answer = Result.failure(err);
      Result<Void> r = handler.handle(envelope(parsed(s, s.currentResume().id().value())));
      assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
      assertThat(r.error().code()).isEqualTo(err.code());
    }
    assertThat(repository.saves).isZero();
  }

  @Test
  void parsingFailureIsSavedForTheCurrentResumeOfALiveSeekerOnly() {
    JobSeeker s = withResume();
    OnResumeParsingFailed handler = new OnResumeParsingFailed(repository);
    UUID current = s.currentResume().id().value();

    handler.handle(
        envelope(new ResumeParsingFailed(s.id(), UUID.randomUUID(), UUID.randomUUID(), "x")));
    assertThat(repository.saves).isZero();

    handler.handle(envelope(new ResumeParsingFailed(s.id(), current, UUID.randomUUID(), "x")));
    assertThat(repository.saves).isEqualTo(1);
    assertThat(s.parseFailed()).isTrue();

    JobSeeker gone = withResume();
    gone.requestDeletion(true);
    handler.handle(
        envelope(
            new ResumeParsingFailed(
                gone.id(), gone.currentResume().id().value(), UUID.randomUUID(), "x")));
    assertThat(repository.saves).isEqualTo(1);
    assertThat(gone.parseFailed()).isFalse();
  }
}
