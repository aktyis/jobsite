package org.jobsite.partnerintegration.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.partnerintegration.domain.model.RowError;

/** System command: stores one row error in its own small transaction. */
public record RecordImportRowErrorCommand(UUID runId, RowError error) implements Command<Void> {}
