package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Handles {@link DisablePublicProfileLinkCommand}. */
public final class DisablePublicProfileLinkHandler
    implements CommandHandler<DisablePublicProfileLinkCommand, Void> {

  private final Seekers seekers;

  public DisablePublicProfileLinkHandler(Seekers seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<DisablePublicProfileLinkCommand> commandType() {
    return DisablePublicProfileLinkCommand.class;
  }

  @Override
  public Result<Void> handle(DisablePublicProfileLinkCommand c) {
    return seekers.change(c.jobSeekerId(), s -> s.disablePublicLink());
  }
}
