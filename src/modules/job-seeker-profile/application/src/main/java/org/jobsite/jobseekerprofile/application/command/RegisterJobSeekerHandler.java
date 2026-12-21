package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import java.util.Arrays;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.domain.model.ContactInfo;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.model.PersonName;
import org.jobsite.jobseekerprofile.domain.port.IdentityProvisioning;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** RegisterJobSeeker (US-05, plan S1): validate, check uniqueness, provision IAM, insert. */
public final class RegisterJobSeekerHandler
    implements CommandHandler<RegisterJobSeekerCommand, JobSeekerId> {

  private final JobSeekerRepository seekers;
  private final IdentityProvisioning identity;
  private final EventPublisher events;
  private final Clock clock;

  public RegisterJobSeekerHandler(
      JobSeekerRepository seekers,
      IdentityProvisioning identity,
      EventPublisher events,
      Clock clock) {
    this.seekers = seekers;
    this.identity = identity;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<RegisterJobSeekerCommand> commandType() {
    return RegisterJobSeekerCommand.class;
  }

  @Override
  public Result<JobSeekerId> handle(RegisterJobSeekerCommand c) {
    try {
      return register(c);
    } finally {
      if (c.password() != null) {
        Arrays.fill(c.password(), '\0');
      }
    }
  }

  private Result<JobSeekerId> register(RegisterJobSeekerCommand c) {
    Result<PersonName> name = PersonName.of(c.firstName(), c.lastName());
    if (name.isFailure()) {
      return Result.failure(name.error());
    }
    Result<EmailAddress> email = EmailAddress.of(c.email());
    if (email.isFailure()) {
      return Result.failure(email.error());
    }
    Result<MobileNumber> mobile = MobileNumber.of(c.mobile());
    if (mobile.isFailure()) {
      return Result.failure(mobile.error());
    }
    if (c.gender() == null || c.password() == null || c.password().length == 0) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    if (seekers.existsByEmail(email.value())) {
      return Result.failure(JobSeekerProfileErrors.emailTaken());
    }
    if (seekers.existsByMobile(mobile.value())) {
      return Result.failure(JobSeekerProfileErrors.mobileTaken());
    }
    Language language = c.preferredLanguage() == null ? Language.AR : c.preferredLanguage();
    Result<UserAccountId> account =
        identity.createSeekerAccount(
            email.value().value(), mobile.value().e164(), c.password(), language);
    if (account.isFailure()) {
      return Result.failure(account.error());
    }
    UserAccountId accountId = account.value();
    JobSeekerId id = new JobSeekerId(accountId.value());
    JobSeeker seeker =
        JobSeeker.register(
            id,
            name.value(),
            new ContactInfo(email.value(), mobile.value()),
            c.gender(),
            language,
            clock.instant());
    Result<Void> added = seekers.add(seeker);
    if (added.isFailure()) {
      identity.deleteUnactivatedAccount(accountId);
      return Result.failure(added.error());
    }
    events.publish(new JobSeekerRegistered(id, language, seeker.registeredAt()));
    return Result.success(id);
  }
}
