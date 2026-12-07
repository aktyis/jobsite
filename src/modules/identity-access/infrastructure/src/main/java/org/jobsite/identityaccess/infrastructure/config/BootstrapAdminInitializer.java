package org.jobsite.identityaccess.infrastructure.config;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.identityaccess.application.command.EnsureBootstrapAdminCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

/**
 * Creates the bootstrap ADMIN at startup when no ADMIN exists (G-XQ-13; no migration): STAFF,
 * ACTIVE, MFA enrollment on first login, password set with the SMS reset code.
 */
public class BootstrapAdminInitializer implements ApplicationListener<ApplicationReadyEvent> {

  private static final Logger LOG = LoggerFactory.getLogger(BootstrapAdminInitializer.class);

  private final CommandBus commands;
  private final IdentityAccessProperties.BootstrapAdmin admin;

  public BootstrapAdminInitializer(
      CommandBus commands, IdentityAccessProperties.BootstrapAdmin admin) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.admin = Objects.requireNonNull(admin, "admin");
  }

  @Override
  public void onApplicationEvent(ApplicationReadyEvent event) {
    if (!admin.configured()) {
      LOG.warn(
          "jobsite.identity-access.bootstrap-admin.email/mobile not set: no bootstrap ADMIN"
              + " is created");
      return;
    }
    Result<Void> result =
        commands.send(new EnsureBootstrapAdminCommand(admin.email(), admin.mobile(), Language.EN));
    if (result.isFailure()) {
      LOG.warn("bootstrap ADMIN not created: {}", result.error().code());
    }
  }
}
