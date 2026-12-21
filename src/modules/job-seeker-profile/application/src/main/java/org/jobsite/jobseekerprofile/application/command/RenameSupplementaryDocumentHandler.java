package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Handles {@link RenameSupplementaryDocumentCommand}. */
public final class RenameSupplementaryDocumentHandler
    implements CommandHandler<RenameSupplementaryDocumentCommand, Void> {

  private final Seekers seekers;

  public RenameSupplementaryDocumentHandler(Seekers seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<RenameSupplementaryDocumentCommand> commandType() {
    return RenameSupplementaryDocumentCommand.class;
  }

  @Override
  public Result<Void> handle(RenameSupplementaryDocumentCommand c) {
    return seekers.change(
        c.jobSeekerId(), s -> s.renameSupplementaryDocument(c.documentId(), c.displayName()));
  }
}
