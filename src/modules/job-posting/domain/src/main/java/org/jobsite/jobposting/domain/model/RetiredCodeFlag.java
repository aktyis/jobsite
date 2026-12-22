package org.jobsite.jobposting.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** A retired taxonomy code a posting still carries (INV-BC07-08); never removed from the posting. */
public record RetiredCodeFlag(CodeType type, String code, TaxonomyVersion retiredIn) {
  public RetiredCodeFlag {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(retiredIn, "retiredIn");
  }
}
