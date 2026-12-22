package org.jobsite.partnerintegration.domain.model;

import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;

/** Which transforms fit which standard fields, and the validity of a mapping (Q-BC08-P15). */
public final class TransformApplicability {

  private static final Set<StandardField> DATE_FIELDS =
      EnumSet.of(StandardField.DATE_POSTED, StandardField.VALID_THROUGH);
  private static final Set<StandardField> LIST_FIELDS =
      EnumSet.of(StandardField.SKILLS, StandardField.EMPLOYMENT_TYPE);
  private static final Set<StandardField> NON_TEXT_FIELDS =
      EnumSet.of(
          StandardField.DATE_POSTED,
          StandardField.VALID_THROUGH,
          StandardField.EXPERIENCE_MIN_YEARS,
          StandardField.EXPERIENCE_MAX_YEARS,
          StandardField.BASE_SALARY_MIN,
          StandardField.BASE_SALARY_MAX,
          StandardField.TOTAL_JOB_OPENINGS);

  private TransformApplicability() {}

  /** The error of an invalid field mapping, or empty. */
  public static Optional<Error> check(FieldMapping m) {
    if (m == null || m.standardField() == null) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed("mappings", "standardField is required"));
    }
    if (m.partnerField() == null || m.partnerField().isBlank()) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed(
              m.standardField().name(), "partnerField must not be blank"));
    }
    String field = m.standardField().name();
    return switch (m.transform()) {
      case null -> Optional.empty();
      case FieldTransform.DateFormat d -> checkDate(field, m.standardField(), d);
      case FieldTransform.SplitList s -> checkSplit(field, m.standardField(), s);
      case FieldTransform.EnumLookup e -> checkLookup(field, m.standardField(), e);
    };
  }

  private static Optional<Error> checkDate(
      String field, StandardField standard, FieldTransform.DateFormat d) {
    if (!DATE_FIELDS.contains(standard)) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed(field, "a date format does not apply here"));
    }
    if (d.pattern() == null || d.pattern().isBlank()) {
      return Optional.of(PartnerIntegrationErrors.validationFailed(field, "date pattern is blank"));
    }
    if (!compiles(d.pattern())) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed(field, "date pattern is not valid"));
    }
    return Optional.empty();
  }

  private static boolean compiles(String pattern) {
    try {
      return DateTimeFormatter.ofPattern(pattern, Locale.ROOT) != null;
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }

  private static Optional<Error> checkSplit(
      String field, StandardField standard, FieldTransform.SplitList s) {
    if (!LIST_FIELDS.contains(standard)) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed(field, "a list split does not apply here"));
    }
    if (s.separator() == null || s.separator().isEmpty()) {
      return Optional.of(PartnerIntegrationErrors.validationFailed(field, "separator is empty"));
    }
    return Optional.empty();
  }

  private static Optional<Error> checkLookup(
      String field, StandardField standard, FieldTransform.EnumLookup e) {
    if (NON_TEXT_FIELDS.contains(standard)) {
      return Optional.of(
          PartnerIntegrationErrors.validationFailed(field, "a lookup table does not apply here"));
    }
    if (e.table().isEmpty()) {
      return Optional.of(PartnerIntegrationErrors.validationFailed(field, "lookup table is empty"));
    }
    return Optional.empty();
  }
}
