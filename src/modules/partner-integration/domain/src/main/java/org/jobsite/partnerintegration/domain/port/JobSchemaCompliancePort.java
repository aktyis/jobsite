package org.jobsite.partnerintegration.domain.port;

import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.StandardSchema;

/** Port to the Schema.org compliance rules of BC-07 (package §7); a synchronous read. */
public interface JobSchemaCompliancePort {

  ComplianceOutcome check(CanonicalJobPosting job);

  StandardSchema standardSchema();
}
