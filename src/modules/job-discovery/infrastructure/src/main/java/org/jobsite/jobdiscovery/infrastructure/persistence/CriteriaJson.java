package org.jobsite.jobdiscovery.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/**
 * The versioned jsonb form of {@link SearchCriteria} (package 11.1, P3-JDBC): its own tree with
 * {@code "schema": 1}, so a later change of the kernel value objects cannot break stored rows.
 * Decimals are stored as strings, dates as ISO text.
 */
public final class CriteriaJson {

  /** Version of the stored form. */
  public static final int SCHEMA = 1;

  private final ObjectMapper mapper;

  public CriteriaJson(ObjectMapper mapper) {
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  /** The jsonb text of the criteria. */
  public String write(SearchCriteria c) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    if (c.keywords() != null) {
      n.put("keywords", c.keywords());
    }
    if (!c.locations().isEmpty()) {
      ArrayNode a = n.putArray("locations");
      c.locations().stream()
          .sorted(
              Comparator.comparing(Location::governorateCode)
                  .thenComparing(l -> l.localityCode() == null ? "" : l.localityCode()))
          .forEach(l -> {
            ObjectNode o = a.addObject();
            o.put("governorate", l.governorateCode());
            if (l.localityCode() != null) {
              o.put("locality", l.localityCode());
            }
          });
    }
    SalaryRange s = c.salaryRange();
    if (s != null) {
      ObjectNode o = n.putObject("salary");
      if (s.min() != null) {
        o.put("min", s.min().toPlainString());
      }
      if (s.max() != null) {
        o.put("max", s.max().toPlainString());
      }
      o.put("currency", s.currency().getCurrencyCode());
    }
    strings(n, "contractTypes", c.contractTypes(), ContractType::name);
    if (c.postedWithin() != null) {
      n.put("postedWithin", c.postedWithin().name());
    }
    if (c.deadlineBefore() != null) {
      n.put("deadlineBefore", c.deadlineBefore().toString());
    }
    strings(n, "skills", c.skills(), SkillCode::value);
    if (c.educationLevel() != null) {
      ObjectNode o = n.putObject("education");
      o.put("code", c.educationLevel().code());
      o.put("rank", c.educationLevel().rank());
    }
    strings(n, "trainings", c.trainings(), TrainingProgramCode::value);
    ExperienceRange e = c.experienceRange();
    if (e != null) {
      ObjectNode o = n.putObject("experience");
      if (e.minYears() != null) {
        o.put("min", e.minYears());
      }
      if (e.maxYears() != null) {
        o.put("max", e.maxYears());
      }
    }
    strings(n, "sectors", c.sectors(), Function.identity());
    try {
      return mapper.writeValueAsString(n);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("criteria cannot be written", ex);
    }
  }

  /** The criteria of a stored jsonb text. */
  public SearchCriteria read(String json) {
    JsonNode n;
    try {
      n = mapper.readTree(json);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("stored criteria are not JSON", ex);
    }
    int schema = n.path("schema").asInt(0);
    if (schema != SCHEMA) {
      throw new IllegalStateException("unknown criteria schema " + schema);
    }
    Set<Location> locations = new HashSet<>();
    for (JsonNode l : n.path("locations")) {
      locations.add(
          new Location(
              l.path("governorate").asText(),
              l.hasNonNull("locality") ? l.path("locality").asText() : null));
    }
    SalaryRange salary = null;
    if (n.has("salary")) {
      JsonNode s = n.get("salary");
      salary =
          new SalaryRange(
              s.hasNonNull("min") ? new BigDecimal(s.path("min").asText()) : null,
              s.hasNonNull("max") ? new BigDecimal(s.path("max").asText()) : null,
              Currency.getInstance(s.path("currency").asText()));
    }
    EducationLevel education = null;
    if (n.has("education")) {
      education =
          new EducationLevel(
              n.path("education").path("code").asText(), n.path("education").path("rank").asInt());
    }
    ExperienceRange experience = null;
    if (n.has("experience")) {
      JsonNode e = n.get("experience");
      experience =
          new ExperienceRange(
              e.hasNonNull("min") ? e.path("min").asInt() : null,
              e.hasNonNull("max") ? e.path("max").asInt() : null);
    }
    return new SearchCriteria(
        n.hasNonNull("keywords") ? n.path("keywords").asText() : null,
        locations,
        salary,
        set(n, "contractTypes", ContractType::valueOf),
        n.hasNonNull("postedWithin") ? PostedWithin.valueOf(n.path("postedWithin").asText()) : null,
        n.hasNonNull("deadlineBefore") ? LocalDate.parse(n.path("deadlineBefore").asText()) : null,
        set(n, "skills", SkillCode::new),
        education,
        set(n, "trainings", TrainingProgramCode::new),
        experience,
        set(n, "sectors", Function.identity()));
  }

  private static <T> void strings(
      ObjectNode n, String field, Set<T> values, Function<T, String> text) {
    if (values.isEmpty()) {
      return;
    }
    ArrayNode a = n.putArray(field);
    values.stream().map(text).sorted().forEach(a::add);
  }

  private static <T> Set<T> set(JsonNode n, String field, Function<String, T> parse) {
    Set<T> out = new HashSet<>();
    for (JsonNode v : n.path(field)) {
      out.add(parse.apply(v.asText()));
    }
    return out;
  }
}
