package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.port.UploadedFile;

/** Queues a partner CSV for import (package §7 {@code ImportPartnerFileService}). */
public record ImportPartnerFileCommand(
    Actor actor, PartnerId partnerId, UploadedFile file, boolean ignoreUnchangedHash)
    implements Command<ImportRunSummary> {

  /** For the REST layer, which does not see the port type. */
  public ImportPartnerFileCommand(
      Actor actor,
      PartnerId partnerId,
      String fileName,
      String contentType,
      byte[] content,
      boolean ignoreUnchangedHash) {
    this(actor, partnerId, new UploadedFile(fileName, contentType, content), ignoreUnchangedHash);
  }
}
