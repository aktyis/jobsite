package org.jobsite.taxonomy.domain.model;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** A standardized occupation in the ISCO-08 hierarchy (BC-02 §5.2; INV-BC02-06). */
public final class Occupation extends CatalogItem<OccupationCode> {

  private final OccupationCode parent;
  private final URI externalRef;

  private Occupation(
      OccupationCode code,
      long version,
      LocalizedText label,
      OccupationCode parent,
      TaxonomyItemStatus status,
      OccupationCode replacedBy,
      URI externalRef,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion) {
    super(
        code,
        version,
        label,
        status,
        replacedBy,
        introducedInVersion,
        lastChangedInVersion,
        retiredInVersion);
    this.parent = parent;
    this.externalRef = externalRef;
  }

  /** A new ACTIVE occupation introduced by the release {@code version}. */
  public static Occupation add(
      OccupationCode code,
      LocalizedText label,
      OccupationCode parent,
      URI externalRef,
      TaxonomyVersion version) {
    return new Occupation(
        code,
        0,
        label,
        parent,
        TaxonomyItemStatus.ACTIVE,
        null,
        externalRef,
        version,
        version,
        null);
  }

  /** Rehydration from persistence. */
  public static Occupation rehydrate(
      OccupationCode code,
      LocalizedText label,
      OccupationCode parent,
      TaxonomyItemStatus status,
      OccupationCode replacedBy,
      URI externalRef,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion,
      long version) {
    return new Occupation(
        code,
        version,
        label,
        parent,
        status,
        replacedBy,
        externalRef,
        introducedInVersion,
        lastChangedInVersion,
        retiredInVersion);
  }

  /** A copy with the same state and version (working copy for a release). */
  public Occupation copy() {
    return rehydrate(
        code(),
        label(),
        parent,
        status(),
        replacedBy(),
        externalRef,
        introducedInVersion(),
        lastChangedInVersion(),
        retiredInVersion(),
        version());
  }

  /** The parent occupation, or {@code null} for a root. */
  public OccupationCode parent() {
    return parent;
  }

  /** ESCO / ISCO URI, or {@code null}. */
  public URI externalRef() {
    return externalRef;
  }
}
