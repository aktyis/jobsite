package org.jobsite.partnerintegration.domain.service;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.partnerintegration.domain.model.Attempt;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.StandardField;

/**
 * The anti-corruption translation of a partner row to the kernel {@link CanonicalJobPosting}
 * (package §7, Q-BC08-P15). Mapped columns only: unknown partner columns are ignored (INV-BC08-10).
 * A failure names the standard field, never the raw value.
 */
public final class PartnerJobTranslator {

  /** The Schema.org employment types (package §7). */
  public static final Set<String> EMPLOYMENT_TYPES =
      Set.of(
          "FULL_TIME",
          "PART_TIME",
          "CONTRACTOR",
          "TEMPORARY",
          "INTERN",
          "VOLUNTEER",
          "PER_DIEM",
          "OTHER");

  private static final class Failure extends Exception {
    private static final long serialVersionUID = 1L;
    final transient StandardField field;
    final String reason;

    Failure(StandardField field, String reason) {
      super(reason, null, false, false);
      this.field = field;
      this.reason = reason;
    }
  }

  public Attempt<CanonicalJobPosting> translate(RawPartnerJob raw, DataMappingVersion mapping) {
    List<FieldMapping> ordered = new ArrayList<>(mapping.fieldMappings());
    ordered.sort(Comparator.comparing(FieldMapping::standardField));
    Map<StandardField, Object> values = new EnumMap<>(StandardField.class);
    try {
      for (FieldMapping m : ordered) {
        if (!raw.fields().containsKey(m.partnerField())) {
          throw new Failure(m.standardField(), "the mapped column is missing");
        }
        String text = raw.fields().get(m.partnerField());
        Object value = text == null || text.isBlank() ? null : convert(m, text.strip());
        if (value != null) {
          values.put(m.standardField(), value);
        }
      }
    } catch (Failure f) {
      return Attempt.rejected(
          PartnerIntegrationErrors.TRANSFORM_FAILED,
          f.field.name(),
          f.field.name() + ": " + f.reason);
    }
    return Attempt.ok(assemble(values));
  }

  @SuppressWarnings("unchecked")
  private static CanonicalJobPosting assemble(Map<StandardField, Object> v) {
    String governorate = (String) v.get(StandardField.JOB_LOCATION_GOVERNORATE);
    String locality = (String) v.get(StandardField.JOB_LOCATION_LOCALITY);
    CanonicalLocation location =
        governorate == null && locality == null
            ? null
            : new CanonicalLocation(governorate, locality);
    return new CanonicalJobPosting(
        (String) v.get(StandardField.TITLE),
        (String) v.get(StandardField.DESCRIPTION),
        (Language) v.get(StandardField.IN_LANGUAGE),
        (LocalDate) v.get(StandardField.DATE_POSTED),
        (LocalDate) v.get(StandardField.VALID_THROUGH),
        (List<String>) v.get(StandardField.EMPLOYMENT_TYPE),
        (String) v.get(StandardField.HIRING_ORGANIZATION_NAME),
        location,
        (String) v.get(StandardField.JOB_LOCATION_TYPE),
        (String) v.get(StandardField.OCCUPATIONAL_CATEGORY),
        (List<String>) v.get(StandardField.SKILLS),
        (String) v.get(StandardField.EDUCATION_REQUIREMENTS),
        (Integer) v.get(StandardField.EXPERIENCE_MIN_YEARS),
        (Integer) v.get(StandardField.EXPERIENCE_MAX_YEARS),
        (BigDecimal) v.get(StandardField.BASE_SALARY_MIN),
        (BigDecimal) v.get(StandardField.BASE_SALARY_MAX),
        (String) v.get(StandardField.SALARY_CURRENCY),
        (Integer) v.get(StandardField.TOTAL_JOB_OPENINGS),
        (URI) v.get(StandardField.URL),
        (String) v.get(StandardField.IDENTIFIER));
  }

  private static Object convert(FieldMapping m, String text) throws Failure {
    StandardField f = m.standardField();
    FieldTransform t = m.transform();
    if (t instanceof FieldTransform.DateFormat d) {
      return date(f, text, d);
    }
    if (t instanceof FieldTransform.SplitList s) {
      return list(f, split(text, s.separator()));
    }
    String single = text;
    if (t instanceof FieldTransform.EnumLookup e) {
      single = e.table().get(text);
      if (single == null) {
        throw new Failure(f, "the value is not in the lookup table");
      }
    }
    return typed(f, single);
  }

  private static Object date(StandardField f, String text, FieldTransform.DateFormat d)
      throws Failure {
    try {
      return LocalDate.parse(text, DateTimeFormatter.ofPattern(d.pattern(), Locale.ROOT));
    } catch (RuntimeException e) {
      throw new Failure(f, "the date does not match the format");
    }
  }

  private static List<String> split(String text, String separator) {
    List<String> out = new ArrayList<>();
    for (String part : text.split(Pattern.quote(separator), -1)) {
      String trimmed = part.strip();
      if (!trimmed.isEmpty()) {
        out.add(trimmed);
      }
    }
    return out;
  }

  private static Object list(StandardField f, List<String> values) throws Failure {
    if (values.isEmpty()) {
      return null;
    }
    if (f == StandardField.EMPLOYMENT_TYPE) {
      checkEmploymentTypes(f, values);
    }
    return values;
  }

  private static void checkEmploymentTypes(StandardField f, List<String> values) throws Failure {
    for (String v : values) {
      if (!EMPLOYMENT_TYPES.contains(v)) {
        throw new Failure(f, "the value is not a Schema.org employment type");
      }
    }
  }

  private static Object typed(StandardField f, String text) throws Failure {
    try {
      return switch (f) {
        case IN_LANGUAGE -> language(f, text);
        case DATE_POSTED, VALID_THROUGH -> LocalDate.parse(text);
        case EMPLOYMENT_TYPE -> list(f, List.of(text));
        case SKILLS -> List.of(text);
        case EXPERIENCE_MIN_YEARS, EXPERIENCE_MAX_YEARS, TOTAL_JOB_OPENINGS ->
            Integer.valueOf(text);
        case BASE_SALARY_MIN, BASE_SALARY_MAX -> new BigDecimal(text);
        case URL -> uri(f, text);
        case JOB_LOCATION_GOVERNORATE,
            JOB_LOCATION_LOCALITY,
            JOB_LOCATION_TYPE,
            TITLE,
            DESCRIPTION,
            HIRING_ORGANIZATION_NAME,
            OCCUPATIONAL_CATEGORY,
            EDUCATION_REQUIREMENTS,
            SALARY_CURRENCY,
            IDENTIFIER ->
            text;
      };
    } catch (Failure e) {
      throw e;
    } catch (RuntimeException e) {
      throw new Failure(f, "the value has an invalid format");
    }
  }

  private static Language language(StandardField f, String text) throws Failure {
    return switch (text.toLowerCase(Locale.ROOT)) {
      case "ar" -> Language.AR;
      case "en" -> Language.EN;
      default -> throw new Failure(f, "the language must be ar or en");
    };
  }

  private static URI uri(StandardField f, String text) throws Failure {
    try {
      URI uri = new URI(text);
      String scheme = uri.getScheme();
      if (!uri.isAbsolute()
          || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
        throw new Failure(f, "the URL must be an absolute http or https link");
      }
      return uri;
    } catch (java.net.URISyntaxException e) {
      throw new Failure(f, "the value is not a valid URL");
    }
  }
}
