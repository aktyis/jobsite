package org.jobsite.taxonomy.domain.model;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * An item of a {@link ReferenceList} (BC-02 §5.4): code, bilingual label, order, attributes and
 * status. Changed only through its list.
 */
public final class ReferenceItem extends Entity<ReferenceCode> {

  private LocalizedText label;
  private int order;
  private Map<String, String> attributes;
  private TaxonomyItemStatus status;
  private final TaxonomyVersion introducedInVersion;
  private TaxonomyVersion retiredInVersion;

  private ReferenceItem(
      ReferenceCode code,
      LocalizedText label,
      int order,
      Map<String, String> attributes,
      TaxonomyItemStatus status,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion retiredInVersion) {
    super(code);
    this.label = Objects.requireNonNull(label, "label");
    this.order = order;
    this.attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    this.status = Objects.requireNonNull(status, "status");
    this.introducedInVersion = Objects.requireNonNull(introducedInVersion, "introducedInVersion");
    this.retiredInVersion = retiredInVersion;
  }

  static ReferenceItem added(
      ReferenceCode code,
      LocalizedText label,
      int order,
      Map<String, String> attributes,
      TaxonomyVersion version) {
    return new ReferenceItem(
        code, label, order, attributes, TaxonomyItemStatus.ACTIVE, version, null);
  }

  /** Rehydration from persistence. */
  public static ReferenceItem rehydrate(
      ReferenceCode code,
      LocalizedText label,
      int order,
      Map<String, String> attributes,
      TaxonomyItemStatus status,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion retiredInVersion) {
    return new ReferenceItem(
        code, label, order, attributes, status, introducedInVersion, retiredInVersion);
  }

  ReferenceItem copy() {
    return new ReferenceItem(
        id(), label, order, attributes, status, introducedInVersion, retiredInVersion);
  }

  void rename(LocalizedText newLabel) {
    this.label = Objects.requireNonNull(newLabel, "label");
  }

  void change(Integer newOrder, Map<String, String> newAttributes) {
    if (newOrder != null) {
      this.order = newOrder;
    }
    if (newAttributes != null) {
      this.attributes = Map.copyOf(newAttributes);
    }
  }

  void retire(TaxonomyVersion version) {
    this.status = TaxonomyItemStatus.RETIRED;
    this.retiredInVersion = version;
  }

  public ReferenceCode code() {
    return id();
  }

  public LocalizedText label() {
    return label;
  }

  public int order() {
    return order;
  }

  public Map<String, String> attributes() {
    return attributes;
  }

  public TaxonomyItemStatus status() {
    return status;
  }

  public boolean isActive() {
    return status == TaxonomyItemStatus.ACTIVE;
  }

  public TaxonomyVersion introducedInVersion() {
    return introducedInVersion;
  }

  /** The version that retired the item, or {@code null}. */
  public TaxonomyVersion retiredInVersion() {
    return retiredInVersion;
  }
}
