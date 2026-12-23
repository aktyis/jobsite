package org.jobsite.identityaccess.application;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.identityaccess.application.command.AssignRoleHandler;
import org.jobsite.identityaccess.application.command.BeginFirstLoginMfaEnrollmentHandler;
import org.jobsite.identityaccess.application.command.ChangePasswordHandler;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentHandler;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentHandler;
import org.jobsite.identityaccess.application.command.CreateStaffAccountHandler;
import org.jobsite.identityaccess.application.command.CreateUserAccountHandler;
import org.jobsite.identityaccess.application.command.DeleteUnactivatedAccountHandler;
import org.jobsite.identityaccess.application.command.DisableUserAccountHandler;
import org.jobsite.identityaccess.application.command.EnableUserAccountHandler;
import org.jobsite.identityaccess.application.command.EnrollMfaHandler;
import org.jobsite.identityaccess.application.command.EnsureBootstrapAdminHandler;
import org.jobsite.identityaccess.application.command.ExtendSessionHandler;
import org.jobsite.identityaccess.application.command.GrantEmployerRoleHandler;
import org.jobsite.identityaccess.application.command.LogInHandler;
import org.jobsite.identityaccess.application.command.LogOutHandler;
import org.jobsite.identityaccess.application.command.RecordPermissionDeniedHandler;
import org.jobsite.identityaccess.application.command.RefineRequestHandler;
import org.jobsite.identityaccess.application.command.RequestEmailVerificationHandler;
import org.jobsite.identityaccess.application.command.RequestPasswordResetHandler;
import org.jobsite.identityaccess.application.command.ResendActivationCodeHandler;
import org.jobsite.identityaccess.application.command.ResetPasswordHandler;
import org.jobsite.identityaccess.application.command.RevokeEmployerRoleHandler;
import org.jobsite.identityaccess.application.command.RevokeRoleHandler;
import org.jobsite.identityaccess.application.command.TriggerPasswordResetHandler;
import org.jobsite.identityaccess.application.command.UnlockAccountHandler;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeHandler;
import org.jobsite.identityaccess.application.command.VerifyEmailHandler;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeHandler;
import org.jobsite.identityaccess.application.command.support.AccessLogWriter;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.IndependentUnit;
import org.jobsite.identityaccess.application.command.support.SecretTokens;
import org.jobsite.identityaccess.application.command.support.SecuritySettingsProvider;
import org.jobsite.identityaccess.application.command.support.SeparateThreadUnit;
import org.jobsite.identityaccess.application.process.CompleteIdentityPurgeHandler;
import org.jobsite.identityaccess.application.process.IdentityPurgeRunner;
import org.jobsite.identityaccess.application.process.StartIdentityPurgeHandler;
import org.jobsite.identityaccess.application.query.ContactLookupService;
import org.jobsite.identityaccess.application.query.FindContactHandler;
import org.jobsite.identityaccess.application.query.GetAccessHistoryHandler;
import org.jobsite.identityaccess.application.query.GetCurrentSessionHandler;
import org.jobsite.identityaccess.application.query.GetPasswordPolicyHandler;
import org.jobsite.identityaccess.application.query.ListRolesHandler;
import org.jobsite.identityaccess.application.query.SearchAccessLogHandler;
import org.jobsite.identityaccess.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.identityaccess.application.subscriber.OnSystemSettingChanged;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;

/** The single place BC-01 handlers are constructed (Foundations §5.6; seam TS-1). */
public final class IdentityAccessApplicationModule {

  public static final ModuleId MODULE = new ModuleId("identity-access");

  private IdentityAccessApplicationModule() {}

  /** Handlers whose failure-path writes run on a separate thread (no transaction manager). */
  public static HandlerSet handlers(IdentityAccessDependencies deps) {
    return handlers(deps, new SeparateThreadUnit());
  }

  /** Handlers whose failure-path writes run in {@code independent} (production: REQUIRES_NEW). */
  public static HandlerSet handlers(IdentityAccessDependencies deps, IndependentUnit independent) {
    IdentityToolkit kit = toolkit(deps, independent);
    return new HandlerSet(
        MODULE,
        List.of(
            new CreateUserAccountHandler(kit),
            new DeleteUnactivatedAccountHandler(kit),
            new VerifyActivationCodeHandler(kit),
            new ResendActivationCodeHandler(kit),
            new LogInHandler(kit),
            new LogOutHandler(kit),
            new ExtendSessionHandler(kit),
            new VerifyMfaCodeHandler(kit),
            new BeginFirstLoginMfaEnrollmentHandler(kit),
            new CompleteFirstLoginMfaEnrollmentHandler(kit),
            new EnrollMfaHandler(kit),
            new ConfirmMfaEnrollmentHandler(kit),
            new ChangePasswordHandler(kit),
            new RequestPasswordResetHandler(kit),
            new ResetPasswordHandler(kit),
            new RequestEmailVerificationHandler(kit),
            new VerifyEmailHandler(kit),
            new CreateStaffAccountHandler(kit),
            new EnsureBootstrapAdminHandler(kit),
            new TriggerPasswordResetHandler(kit),
            new UnlockAccountHandler(kit),
            new DisableUserAccountHandler(kit),
            new EnableUserAccountHandler(kit),
            new AssignRoleHandler(kit),
            new RevokeRoleHandler(kit),
            new GrantEmployerRoleHandler(kit),
            new RevokeEmployerRoleHandler(kit),
            new RecordPermissionDeniedHandler(kit),
            new RefineRequestHandler(kit),
            new CompleteIdentityPurgeHandler(kit)),
        List.of(
            new GetCurrentSessionHandler(kit),
            new GetPasswordPolicyHandler(kit.settingsProvider()),
            new SearchAccessLogHandler(deps.accessLog()),
            new FindContactHandler(deps.accounts()),
            new GetAccessHistoryHandler(deps.accessLog()),
            new ListRolesHandler()),
        List.of(
            new OnAccountDeletionRequested(new StartIdentityPurgeHandler(kit)),
            new OnSystemSettingChanged(deps.securitySettings(), deps.clock())));
  }

  /** The public {@link IdentityProvider} over the buses. */
  public static IdentityProvider identityProvider(CommandBus commands, QueryBus queries) {
    return new IdentityProviderService(commands);
  }

  /** The public staff-only {@link IdentityAdministration} over the buses. */
  public static IdentityAdministration identityAdministration(
      CommandBus commands, QueryBus queries) {
    return new IdentityAdministrationService(commands, queries);
  }

  /** The public {@link ContactLookup} over the query bus. */
  public static ContactLookup contactLookup(QueryBus queries) {
    return new ContactLookupService(queries);
  }

  /** The scheduled purge driver (Q-BC01-P05). */
  public static IdentityPurgeRunner purgeRunner(IdentityAccessDependencies deps, CommandBus bus) {
    return new IdentityPurgeRunner(toolkit(deps, new SeparateThreadUnit()), bus);
  }

  private static IdentityToolkit toolkit(
      IdentityAccessDependencies deps, IndependentUnit independent) {
    return new IdentityToolkit(
        deps.accounts(),
        deps.otpChallenges(),
        deps.sessions(),
        deps.mfaEnrollmentTickets(),
        deps.accessLog(),
        new SecuritySettingsProvider(deps.securitySettings()),
        deps.externalIdentityProvider(),
        deps.messageSender(),
        deps.otpCodeGenerator(),
        deps.secretHasher(),
        deps.clock(),
        deps.ids(),
        deps.events(),
        deps.messageContext(),
        deps.publicBaseUrl(),
        new AccessLogWriter(deps.accessLog(), deps.clock(), deps.ids()),
        independent,
        new SecretTokens());
  }
}
