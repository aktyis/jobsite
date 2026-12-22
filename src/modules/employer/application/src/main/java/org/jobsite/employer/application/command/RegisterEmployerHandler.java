package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Arrays;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.ContactInfo;
import org.jobsite.employer.domain.model.EmailAddress;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.FieldLimits;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * Step 1 (plan S1): validate, check uniqueness, provision the IAM owner account, save; a save
 * failure after provisioning deletes the account again (XR-13a, Q-BC05-P12). The password goes to
 * IAM only and is zeroed afterwards; contact data is never logged.
 */
public final class RegisterEmployerHandler
    implements CommandHandler<RegisterEmployerCommand, EmployerId> {

  private static final System.Logger LOG =
      System.getLogger(RegisterEmployerHandler.class.getName());

  private final EmployerRepository employers;
  private final IdentityProvisioning iam;
  private final EventPublisher events;
  private final Clock clock;
  private final IdGenerator ids;

  public RegisterEmployerHandler(
      EmployerRepository employers,
      IdentityProvisioning iam,
      EventPublisher events,
      Clock clock,
      IdGenerator ids) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.iam = Objects.requireNonNull(iam, "iam");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<RegisterEmployerCommand> commandType() {
    return RegisterEmployerCommand.class;
  }

  @Override
  public Result<EmployerId> handle(RegisterEmployerCommand c) {
    try {
      return register(c);
    } finally {
      if (c.password() != null) {
        Arrays.fill(c.password(), '\0');
      }
    }
  }

  private Result<EmployerId> register(RegisterEmployerCommand c) {
    if (c.companyName() == null
        || c.companyName().isBlank()
        || FieldLimits.check("companyName", c.companyName(), FieldLimits.NAME).isFailure()) {
      return Result.failure(EmployerErrors.fieldInvalid("companyName"));
    }
    Result<EmailAddress> email = EmailAddress.of(c.email());
    Result<MobileNumber> mobile = MobileNumber.of(c.mobile());
    Result<CompanyId> companyId = CompanyId.of(c.companyId());
    Result<RegistrationNumber> regNo = RegistrationNumber.optional(c.registrationNumber());
    Result<VatNumber> vat = VatNumber.optional(c.vatNumber());
    Result<Void> invalid = Result.firstFailure(email, mobile, companyId, regNo, vat);
    if (invalid.isFailure()) {
      return Result.failure(invalid.error());
    }
    if (employers.existsByCompanyId(companyId.value())) {
      return Result.failure(EmployerErrors.companyIdTaken());
    }
    if (regNo.value() != null && employers.existsByRegistrationNumber(regNo.value())) {
      return Result.failure(EmployerErrors.registrationNumberTaken());
    }
    Result<UserAccountId> owner =
        iam.createEmployerOwnerAccount(
            email.value().value(), mobile.value().value(), c.password(), c.preferredLanguage());
    if (owner.isFailure()) {
      return Result.failure(owner.error());
    }
    Employer employer =
        Employer.register(
            EmployerId.newId(ids),
            c.companyName(),
            new ContactInfo(email.value(), mobile.value()),
            new CompanyIdentity(companyId.value(), regNo.value(), vat.value()),
            c.preferredLanguage(),
            owner.value(),
            clock.instant());
    Result<Void> added;
    try {
      added = employers.add(employer);
    } catch (RuntimeException e) {
      compensate(owner.value());
      throw e;
    }
    if (added.isFailure()) {
      compensate(owner.value());
      return Result.failure(added.error());
    }
    DomainEvents.publish(events, employer);
    return Result.success(employer.id());
  }

  private void compensate(UserAccountId owner) {
    Result<Void> deleted = iam.deleteUnactivatedAccount(owner);
    if (deleted.isFailure()) {
      LOG.log(
          System.Logger.Level.ERROR,
          "registration compensation failed: owner account {0} left unactivated ({1})",
          owner,
          deleted.error().code());
    }
  }
}
