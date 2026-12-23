package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.employer.application.subscriber.OnUserAccountActivated;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.ContactInfo;
import org.jobsite.employer.domain.model.EmailAddress;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.junit.jupiter.api.Test;

/** SAGA-ER-2 and review N2/N7: only the OWNER's activation activates the employer. */
class OnUserAccountActivatedTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final OnUserAccountActivated handler =
      new OnUserAccountActivated(employers, events, clock);
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final Employer employer =
      employers.put(
          Employer.register(
              new EmployerId(UUID.randomUUID()),
              "Acme",
              new ContactInfo(
                  EmailAddress.of("o@acme.test").value(), MobileNumber.of("+970599000001").value()),
              new CompanyIdentity(CompanyId.of("C-A1").value(), null, null),
              Language.EN,
              owner,
              Fixtures.T0));

  private Result<Void> activated(UserAccountId account, Instant at) {
    return handler.handle(
        new EventEnvelope<>(
            UUID.randomUUID(),
            "identity-access.UserAccountActivated",
            1,
            at,
            "UserAccount",
            account.value().toString(),
            UUID.randomUUID(),
            null,
            new UserAccountActivated(account, AccountType.EMPLOYER, at)));
  }

  @Test
  void theOwnersActivationActivatesTheEmployer() {
    assertThat(activated(owner, Fixtures.T0).isSuccess()).isTrue();

    assertThat(employer.status()).isEqualTo(EmployerStatus.ACTIVE);
  }

  @Test
  void aNonOwnerMembersActivationChangesNothing() {
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    employer.addMember(recruiter, MembershipRole.RECRUITER, owner, Fixtures.T0);

    assertThat(activated(recruiter, Fixtures.T0).isSuccess()).isTrue();

    assertThat(employer.status()).isEqualTo(EmployerStatus.PENDING_ACTIVATION);
    assertThat(events.events()).isEmpty();
  }

  @Test
  void anUnknownAccountIsRetriedInsideTheWindowThenAcknowledged() {
    UserAccountId stranger = new UserAccountId(UUID.randomUUID());

    Result<Void> early = activated(stranger, clock.instant());
    assertThat(early.error().code()).isEqualTo("EMPLOYER_OWNER_NOT_FOUND_YET");
    assertThat(early.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);

    clock.advance(Duration.ofDays(2));
    assertThat(activated(stranger, Fixtures.T0).isSuccess()).isTrue();
  }
}
