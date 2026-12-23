package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * State and lifecycle shared by the catalog aggregates {@link Skill}, {@link Occupation} and {@link
 * TrainingProgram} (BC-02 §5.1–5.3, §5.7): bilingual label, ACTIVE → RETIRED with an optional
 * replacement of the same type (INV-BC02-04), and the release versions that introduced, last
 * changed and retired the item.
 *
 * @param <C> the code type (kernel K-11 code)
 */
public abstract class CatalogItem<C extends Identifier> extends AggregateRoot<C> {

  private LocalizedText label;
  private TaxonomyItemStatus status;
  private C replacedBy;
  private final TaxonomyVersion introducedInVersion;
  private TaxonomyVersion lastChangedInVersion;
  private TaxonomyVersion retiredInVersion;

  /** State of a catalog item at rehydration or creation. */
  protected CatalogItem(
      C code,
      long version,
      LocalizedText label,
      TaxonomyItemStatus status,
      C replacedBy,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion) {
    super(code, version);
    this.label = Objects.requireNonNull(label, "label");
    this.status = Objects.requireNonNull(status, "status");
    this.replacedBy = replacedBy;
    this.introducedInVersion = Objects.requireNonNull(introducedInVersion, "introducedInVersion");
    this.lastChangedInVersion =
        Objects.requireNonNull(lastChangedInVersion, "lastChangedInVersion");
    this.retiredInVersion = retiredInVersion;
  }

  /** The item's code (its identity, immutable). */
  public final C code() {
    return id();
  }

  /**
   * Whether the item still accepts a change (rename, synonym change): a RETIRED item is final
   * (INV-BC02-04, G-W1-BC02-RETIRED) → {@code TAXONOMY_ITEM_ALREADY_RETIRED}.
   */
  public final Result<Void> canChange() {
    return status == TaxonomyItemStatus.RETIRED
        ? Result.failure(TaxonomyErrors.itemAlreadyRetired())
        : Result.success();
  }

  /** Replaces both labels; the code stays (RENAMED). A RETIRED item refuses (INV-BC02-04). */
  public Result<Void> rename(LocalizedText newLabel, TaxonomyVersion version) {
    Objects.requireNonNull(newLabel, "label");
    Result<Void> changeable = canChange();
    if (changeable.isFailure()) {
      return changeable;
    }
    this.label = newLabel;
    touch(version);
    return Result.success();
  }

  /**
   * Retires the item (INV-BC02-04): it keeps code and labels; {@code replacement} (nullable) must
   * not be the item itself. Whether the replacement is an ACTIVE item of the same type is checked
   * by {@code ReplacementSpecification}.
   */
  public Result<Void> retire(C replacement, TaxonomyVersion version) {
    if (status == TaxonomyItemStatus.RETIRED) {
      return Result.failure(TaxonomyErrors.itemAlreadyRetired());
    }
    if (replacement != null && replacement.equals(code())) {
      return Result.failure(TaxonomyErrors.replacementInvalid());
    }
    this.status = TaxonomyItemStatus.RETIRED;
    this.replacedBy = replacement;
    this.retiredInVersion = version;
    touch(version);
    return Result.success();
  }

  /** Records a change applied by the release {@code version}. */
  protected final void touch(TaxonomyVersion version) {
    this.lastChangedInVersion = Objects.requireNonNull(version, "version");
  }

  public final LocalizedText label() {
    return label;
  }

  public final TaxonomyItemStatus status() {
    return status;
  }

  public final boolean isActive() {
    return status == TaxonomyItemStatus.ACTIVE;
  }

  /** The replacement of a retired item, or {@code null}. */
  public final C replacedBy() {
    return replacedBy;
  }

  public final TaxonomyVersion introducedInVersion() {
    return introducedInVersion;
  }

  public final TaxonomyVersion lastChangedInVersion() {
    return lastChangedInVersion;
  }

  /** The version that retired the item, or {@code null}. */
  public final TaxonomyVersion retiredInVersion() {
    return retiredInVersion;
  }
}
