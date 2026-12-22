package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * INV-17: OWNER check → member and not the last OWNER (INV-05) → IAM revoke → save; a failed save
 * grants the IAM role again (compensation).
 */
public final class RemoveMemberHandler implements CommandHandler<RemoveMemberCommand, Void> {

  private final EmployerRepository employers;
  private final IdentityProvisioning iam;
  private final Clock clock;

  public RemoveMemberHandler(EmployerRepository employers, IdentityProvisioning iam, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.iam = Objects.requireNonNull(iam, "iam");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<RemoveMemberCommand> commandType() {
    return RemoveMemberCommand.class;
  }

  @Override
  public Result<Void> handle(RemoveMemberCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(employers, c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    Result<EmployerMembership> member = e.removableMember(c.userAccountId());
    if (member.isFailure()) {
      return Result.failure(member.error());
    }
    Result<Void> revoked = iam.revokeEmployerRole(c.userAccountId(), member.value().role());
    if (revoked.isFailure()) {
      return revoked;
    }
    Result<Void> saved;
    try {
      saved =
          e.removeMember(c.userAccountId(), c.actor().userAccountId(), clock.instant())
              .flatMap(v -> employers.save(e));
    } catch (RuntimeException ex) {
      iam.grantEmployerRole(c.userAccountId(), member.value().role());
      throw ex;
    }
    if (saved.isFailure()) {
      iam.grantEmployerRole(c.userAccountId(), member.value().role());
    }
    return saved;
  }
}
