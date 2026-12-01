package org.jobsite.jobposting.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;

/**
 * Schema.org compliance rules, for BC-08 only (XR-04, G-XQ-04; package §9.3). The records are the
 * kernel's {@code schemaorg} Published Language; the rules live only in the BC-07 domain.
 */
public interface JobPostingSchemaCompliance {

  /** Checks a canonical posting against the PARTNER_SOURCE rules. */
  ComplianceResultView check(CanonicalJobPosting job);

  /** The standard job schema: one field per {@code CanonicalJobPosting} component. */
  StandardJobSchemaView standardSchema();
}
