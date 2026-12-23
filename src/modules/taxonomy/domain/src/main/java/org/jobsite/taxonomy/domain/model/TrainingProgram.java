package org.jobsite.taxonomy.domain.model;

import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** A standardized training or certification entry (BC-02 §5.3). */
public final class TrainingProgram extends CatalogItem<TrainingProgramCode> {

  /** Maximum provider length ({@code training_program.provider varchar(200)}). */
  public static final int MAX_PROVIDER_LENGTH = 200;

  private final String provider;

  private TrainingProgram(
      TrainingProgramCode code,
      long version,
      LocalizedText label,
      String provider,
      TaxonomyItemStatus status,
      TrainingProgramCode replacedBy,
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
    if (provider != null && provider.length() > MAX_PROVIDER_LENGTH) {
      throw new IllegalArgumentException("provider longer than " + MAX_PROVIDER_LENGTH);
    }
    this.provider = provider;
  }

  /** A new ACTIVE training program introduced by the release {@code version}. */
  public static TrainingProgram add(
      TrainingProgramCode code, LocalizedText label, String provider, TaxonomyVersion version) {
    return new TrainingProgram(
        code, 0, label, provider, TaxonomyItemStatus.ACTIVE, null, version, version, null);
  }

  /** Rehydration from persistence. */
  public static TrainingProgram rehydrate(
      TrainingProgramCode code,
      LocalizedText label,
      String provider,
      TaxonomyItemStatus status,
      TrainingProgramCode replacedBy,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion,
      long version) {
    return new TrainingProgram(
        code,
        version,
        label,
        provider,
        status,
        replacedBy,
        introducedInVersion,
        lastChangedInVersion,
        retiredInVersion);
  }

  /** A copy with the same state and version (working copy for a release). */
  public TrainingProgram copy() {
    return rehydrate(
        code(),
        label(),
        provider,
        status(),
        replacedBy(),
        introducedInVersion(),
        lastChangedInVersion(),
        retiredInVersion(),
        version());
  }

  /** The provider, or {@code null}. */
  public String provider() {
    return provider;
  }
}
