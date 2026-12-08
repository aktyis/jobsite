package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.application.command.support.OtpIssuer;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.service.UserAccountFactory;

/**
 * {@link CreateUserAccountCommand} (AC-BC01-01..03, 38, 42): validate, create the IdP user, store
 * the PENDING_ACTIVATION account and send exactly one activation SMS. No event.
 */
public final class CreateUserAccountHandler
    implements CommandHandler<CreateUserAccountCommand, UserAccountId> {

  private final IdentityToolkit kit;
  private final AccountProvisioning provisioning;
  private final OtpIssuer otp;

  public CreateUserAccountHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.provisioning = new AccountProvisioning(kit);
    this.otp = new OtpIssuer(kit);
  }

  @Override
  public Class<CreateUserAccountCommand> commandType() {
    return CreateUserAccountCommand.class;
  }

  @Override
  public Result<UserAccountId> handle(CreateUserAccountCommand c) {
    if (c.accountType() == null || c.preferredLanguage() == null) {
      return Result.failure(IdentityAccessErrors.roleNotAssignable());
    }
    Result<LoginIdentity> identity = provisioning.identity(c.email(), c.mobile());
    if (identity.isFailure()) {
      return Result.failure(identity.error());
    }
    UserAccountId id = UserAccountId.newId(kit.ids());
    Result<UserAccount> created =
        UserAccountFactory.create(
            id,
            Mappings.toDomain(c.accountType()),
            identity.value(),
            c.preferredLanguage(),
            c.initialRole() == null ? Set.of() : Set.of(c.initialRole()),
            kit.now());
    if (created.isFailure()) {
      return Result.failure(created.error());
    }
    RawPassword password = new RawPassword(c.password());
    Result<Void> policy = kit.settings().password().check(password);
    if (policy.isFailure()) {
      return Result.failure(policy.error());
    }
    Result<Void> free = provisioning.free(identity.value());
    if (free.isFailure()) {
      return Result.failure(free.error());
    }
    Result<Void> idp = kit.idp().createUser(id, identity.value(), password);
    if (idp.isFailure()) {
      return Result.failure(idp.error());
    }
    UserAccount account = created.value();
    Result<Void> added = kit.accounts().add(account);
    if (added.isFailure()) {
      AccountProvisioning.deleteOrphan(kit, id);
      return Result.failure(added.error());
    }
    OtpCode code = otp.issue(id, OtpPurpose.ACCOUNT_ACTIVATION);
    kit.sender().sendActivationCode(account.mobile(), code, account.preferredLanguage());
    return Result.success(id);
  }
}
