package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.buildingblocks.application.Query;

/** Reader query for other modules; no actor. */
public record FindSettingsByPrefix(String prefix) implements Query<List<SystemSettingView>> {}
