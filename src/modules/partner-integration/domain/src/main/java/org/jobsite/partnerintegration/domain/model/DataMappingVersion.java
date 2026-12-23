package org.jobsite.partnerintegration.domain.model;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * One version of a partner's column mapping (package §5.1, §5.3). Created and changed only through
 * {@link PartnerJobSite}.
 */
public final class DataMappingVersion {

  private final int version;
  private Set<FieldMapping> fieldMappings;
  private MappingState state;
  private Instant savedAt;
  private Instant activatedAt;
  private Instant retiredAt;

  private DataMappingVersion(
      int version,
      Set<FieldMapping> fieldMappings,
      MappingState state,
      Instant savedAt,
      Instant activatedAt,
      Instant retiredAt) {
    this.version = version;
    this.fieldMappings = Set.copyOf(fieldMappings);
    this.state = state;
    this.savedAt = savedAt;
    this.activatedAt = activatedAt;
    this.retiredAt = retiredAt;
  }

  static DataMappingVersion draft(int version, Set<FieldMapping> fieldMappings, Instant now) {
    return new DataMappingVersion(version, fieldMappings, MappingState.DRAFT, now, null, null);
  }

  /** Rehydration from persistence. */
  public static DataMappingVersion restore(
      int version,
      Set<FieldMapping> fieldMappings,
      MappingState state,
      Instant savedAt,
      Instant activatedAt,
      Instant retiredAt) {
    return new DataMappingVersion(version, fieldMappings, state, savedAt, activatedAt, retiredAt);
  }

  void replace(Set<FieldMapping> mappings, Instant now) {
    this.fieldMappings = Set.copyOf(mappings);
    this.savedAt = now;
  }

  void activate(Instant now) {
    this.state = MappingState.ACTIVE;
    this.activatedAt = now;
  }

  void retire(Instant now) {
    this.state = MappingState.RETIRED;
    this.retiredAt = now;
  }

  public int version() {
    return version;
  }

  public Set<FieldMapping> fieldMappings() {
    return fieldMappings;
  }

  public MappingState state() {
    return state;
  }

  public Instant savedAt() {
    return savedAt;
  }

  public Instant activatedAt() {
    return activatedAt;
  }

  public Instant retiredAt() {
    return retiredAt;
  }

  /** The standard fields this version maps. */
  public Set<StandardField> mappedFields() {
    Set<StandardField> fields = new LinkedHashSet<>();
    for (FieldMapping m : fieldMappings) {
      fields.add(m.standardField());
    }
    return fields;
  }
}
