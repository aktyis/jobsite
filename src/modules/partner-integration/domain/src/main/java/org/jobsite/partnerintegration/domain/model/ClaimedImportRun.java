package org.jobsite.partnerintegration.domain.model;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** A run handed to the worker: its file content and flags; {@code reclaimed} after a crash. */
public record ClaimedImportRun(
    UUID id,
    PartnerId partnerId,
    String fileName,
    byte[] content,
    boolean ignoreUnchangedHash,
    boolean reclaimed) {}
