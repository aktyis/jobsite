package org.jobsite.jobposting.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;

public record CheckComplianceQuery(CanonicalJobPosting job)
    implements Query<ComplianceResultView> {}
