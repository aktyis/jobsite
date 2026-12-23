package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Recent purge runs. */
public record ListPurgeRuns(int limit, Actor actor) implements Query<List<PurgeRunRow>> {}
