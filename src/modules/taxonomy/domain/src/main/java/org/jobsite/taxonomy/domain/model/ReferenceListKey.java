package org.jobsite.taxonomy.domain.model;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * The reference lists, fixed by code (BC-02 §5.4; domain copy of the contract enum, Q-BC02-P08),
 * with their metadata: whether the list is ordered ({@code order} = rank) and which attributes its
 * items carry (INV-BC02-15). Every declared attribute is required.
 */
public enum ReferenceListKey implements Identifier {
  EDUCATION_LEVEL(true, Map.of()),
  INDUSTRY(false, Map.of()),
  COMPANY_SIZE(true, Map.of()),
  GOVERNORATE(false, Map.of("region", Set.of("WEST_BANK", "GAZA"))),
  LOCALITY(false, Map.of()),
  LANGUAGE_LEVEL(true, Map.of());

  private final boolean ordered;
  private final Map<String, Set<String>> allowedAttributes;

  ReferenceListKey(boolean ordered, Map<String, Set<String>> allowedAttributes) {
    this.ordered = ordered;
    this.allowedAttributes = allowedAttributes;
  }

  /** Whether {@code order} is a rank with distinct values among ACTIVE items (INV-BC02-07). */
  public boolean ordered() {
    return ordered;
  }

  /** Attribute name → allowed values; every declared attribute is required. */
  public Map<String, Set<String>> allowedAttributes() {
    return allowedAttributes;
  }

  /**
   * INV-BC02-15: no undeclared attribute, every declared attribute present with an allowed value;
   * failure {@code TAXONOMY_ATTRIBUTE_INVALID}.
   */
  public Result<Void> checkAttributes(Map<String, String> attributes) {
    Map<String, String> given = attributes == null ? Map.of() : attributes;
    for (String name : given.keySet()) {
      if (!allowedAttributes.containsKey(name)) {
        return Result.failure(TaxonomyErrors.attributeInvalid());
      }
    }
    for (Map.Entry<String, Set<String>> declared : allowedAttributes.entrySet()) {
      String value = given.get(declared.getKey());
      if (value == null || !declared.getValue().contains(value)) {
        return Result.failure(TaxonomyErrors.attributeInvalid());
      }
    }
    return Result.success();
  }

  /** The key with this exact name, if any. */
  public static Optional<ReferenceListKey> parse(String name) {
    if (name == null) {
      return Optional.empty();
    }
    for (ReferenceListKey key : values()) {
      if (key.name().equals(name)) {
        return Optional.of(key);
      }
    }
    return Optional.empty();
  }
}
