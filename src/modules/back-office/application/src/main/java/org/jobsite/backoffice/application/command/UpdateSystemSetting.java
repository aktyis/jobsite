package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Changes a system setting; the reason is optional. */
public record UpdateSystemSetting(SettingKey key, String newValue, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
