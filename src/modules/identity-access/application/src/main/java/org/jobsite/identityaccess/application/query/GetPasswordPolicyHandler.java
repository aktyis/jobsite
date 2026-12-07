package org.jobsite.identityaccess.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.SecuritySettingsProvider;
import org.jobsite.identityaccess.domain.model.PasswordPolicy;

/** {@link GetPasswordPolicy}. */
public final class GetPasswordPolicyHandler
    implements QueryHandler<GetPasswordPolicy, PasswordPolicyView> {

  private final SecuritySettingsProvider settings;

  public GetPasswordPolicyHandler(SecuritySettingsProvider settings) {
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  @Override
  public Class<GetPasswordPolicy> queryType() {
    return GetPasswordPolicy.class;
  }

  @Override
  public Result<PasswordPolicyView> handle(GetPasswordPolicy query) {
    PasswordPolicy p = settings.current().password();
    return Result.success(
        new PasswordPolicyView(
            p.minLength(),
            p.requireUpper(),
            p.requireLower(),
            p.requireDigit(),
            p.requireSymbol()));
  }
}
