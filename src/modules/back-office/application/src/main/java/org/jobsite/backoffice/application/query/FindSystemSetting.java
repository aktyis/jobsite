package org.jobsite.backoffice.application.query;

import java.util.Optional;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.buildingblocks.application.Query;

/** Reader query for other modules; no actor. */
public record FindSystemSetting(String key) implements Query<Optional<SystemSettingView>> {}
