package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * INV-17: OWNER check → not a member anywhere (INV-06) → IAM grant → save; a failed save revokes
 * the IAM role again (compensation).
 */
public final class AddMemberHandler implements CommandHandler<AddMemberCommand, Void> {

  private final EmployerRepository employers;
  private final IdentityProvisioning iam;
  private final Clock clock;

  public AddMemberHandler(EmployerRepository employers, IdentityProvisioning iam, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.iam = Objects.requireNonNull(iam, "iam");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<AddMemberCommand> commandType() {
    return AddMemberCommand.class;
  }

  @Override
  public Result<Void> handle(AddMemberCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(employers, c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    if (employers.findByMemberUserAccountId(c.userAccountId()).isPresent()) {
      return Result.failure(EmployerErrors.userAlreadyMember());
    }
    Result<Void> granted = iam.grantEmployerRole(c.userAccountId(), c.role());
    if (granted.isFailure()) {
      return granted;
    }
    Employer e = loaded.value();
    Result<Void> saved;
    try {
      saved =
          e.addMember(c.userAccountId(), c.role(), c.actor().userAccountId(), clock.instant())
              .flatMap(v -> employers.save(e));
    } catch (RuntimeException ex) {
      iam.revokeEmployerRole(c.userAccountId(), c.role());
      throw ex;
    }
    if (saved.isFailure()) {
      iam.revokeEmployerRole(c.userAccountId(), c.role());
    }
    return saved;
  }
}
