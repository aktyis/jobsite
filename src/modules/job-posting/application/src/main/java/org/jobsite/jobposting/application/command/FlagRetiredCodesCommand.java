package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;

public record FlagRetiredCodesCommand(RetiredCodeFlagTask task) implements Command<Void> {}
