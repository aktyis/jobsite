package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** All settings. */
public record ListSystemSettings(Actor actor) implements Query<List<SettingView>> {}
