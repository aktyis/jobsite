package org.jobsite.applicationtracking.application.query;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.buildingblocks.application.Query;

/** The no-personal-data summary served through {@code ApplicationReader}. */
public record FindApplicationSummary(UUID applicationId)
    implements Query<Optional<ApplicationSummaryView>> {}
