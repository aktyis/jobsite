package org.jobsite.partnerintegration.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Which standard fields a mapping must cover before it can become ACTIVE (INV-BC08-03, Q-BC08-P03):
 * every field BC-07 flags {@code requiredForPartner}, except that HIRING_ORGANIZATION_NAME is
 * exempt (it falls back to the source name) and JOB_LOCATION_GOVERNORATE and JOB_LOCATION_TYPE form
 * one group satisfied by either.
 */
public final class RequiredFieldsPolicy {

  private RequiredFieldsPolicy() {}

  /** Whether the standard schema view shows {@code field} as required. */
  public static boolean isRequired(StandardField field, StandardSchema schema) {
    if (field == StandardField.HIRING_ORGANIZATION_NAME) {
      return false;
    }
    return schema.spec(field).map(StandardFieldSpec::requiredForPartner).orElse(false);
  }

  /** The required fields not covered by {@code mapped}, in {@link StandardField} order. */
  public static List<StandardField> missing(Set<StandardField> mapped, StandardSchema schema) {
    boolean groupRequired =
        isRequired(StandardField.JOB_LOCATION_GOVERNORATE, schema)
            || isRequired(StandardField.JOB_LOCATION_TYPE, schema);
    boolean groupSatisfied =
        mapped.contains(StandardField.JOB_LOCATION_GOVERNORATE)
            || mapped.contains(StandardField.JOB_LOCATION_TYPE);
    List<StandardField> missing = new ArrayList<>();
    for (StandardField f : StandardField.values()) {
      if (f == StandardField.JOB_LOCATION_GOVERNORATE || f == StandardField.JOB_LOCATION_TYPE) {
        continue;
      }
      if (isRequired(f, schema) && !mapped.contains(f)) {
        missing.add(f);
      }
    }
    if (groupRequired && !groupSatisfied) {
      missing.add(
          isRequired(StandardField.JOB_LOCATION_GOVERNORATE, schema)
              ? StandardField.JOB_LOCATION_GOVERNORATE
              : StandardField.JOB_LOCATION_TYPE);
      missing.sort(null);
    }
    return List.copyOf(missing);
  }
}
