package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;

/** Upload limits for CV and supplementary documents (G-XQ-21). */
public record GetUploadRulesQuery() implements Query<UploadRulesDto> {}
