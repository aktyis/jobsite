package org.jobsite.partnerintegration.domain.model;

import java.util.Map;
import java.util.Objects;

/** Transform applied to a raw partner value (package §5.1, Q-BC08-P15, Q-BC08-P17). */
public sealed interface FieldTransform {

  /** Parses a date with a {@code DateTimeFormatter} pattern. */
  record DateFormat(String pattern) implements FieldTransform {}

  /** Replaces an exact (trimmed) partner value by a canonical value. */
  record EnumLookup(Map<String, String> table) implements FieldTransform {
    public EnumLookup {
      table = Map.copyOf(Objects.requireNonNull(table, "table"));
    }
  }

  /** Splits a value into a list. */
  record SplitList(String separator) implements FieldTransform {}
}
