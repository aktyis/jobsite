package org.jobsite.employer.application.query;

import org.jobsite.buildingblocks.application.Query;

/** The BC-03 upload rules of logo, image and document (package §10). */
public record GetUploadRulesQuery() implements Query<UploadRulesDto> {}
