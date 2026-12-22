package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The inputs a score was computed from; equal stamps give equal scores (INV-BC11-12). */
public record ComputationStamp(
    PolicyVersionNumber policyVersion,
    int seekerProfileVersion,
    int preferenceRevision,
    int jobProfileVersion)
    implements ValueObject {

  public ComputationStamp {
    Objects.requireNonNull(policyVersion, "policyVersion");
  }
}
