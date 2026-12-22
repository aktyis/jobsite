package org.jobsite.matching.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.ExperienceSummary;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.MatchScore;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SkillImportance;
import org.jobsite.matching.domain.model.SkillType;
import org.jobsite.matching.domain.model.WeightedSkill;

/**
 * Hand-written, versioned JSON shape ({@code "schema":1}) of the jsonb columns (package section
 * 11). The shapes carry codes, numbers and enum names only.
 */
public final class MatchingJson {

  static final int SCHEMA = 1;

  private final ObjectMapper mapper;

  public MatchingJson(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  // ------------------------------------------------------------------ seeker profile

  String write(SeekerMatchingProfile p) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    n.set("skills", skills(p.skills()));
    n.set("educationLevel", education(p.educationLevel()));
    ArrayNode training = n.putArray("trainingPrograms");
    p.trainingPrograms().stream().map(TrainingProgramCode::value).sorted().forEach(training::add);
    if (p.experience() == null) {
      n.putNull("experience");
    } else {
      ObjectNode e = n.putObject("experience");
      e.put("totalYears", p.experience().totalYears());
      ObjectNode by = e.putObject("byOccupation");
      p.experience().yearsByOccupation().forEach((k, v) -> by.put(k.value(), v));
    }
    n.set("locations", locations(p.locations()));
    n.set("salary", salary(p.salaryExpectation()));
    ArrayNode arrangements = n.putArray("arrangements");
    p.workArrangements().stream().map(Enum::name).sorted().forEach(arrangements::add);
    return json(n);
  }

  SeekerMatchingProfile readSeeker(String json) {
    JsonNode n = tree(json);
    ExperienceSummary experience = null;
    JsonNode e = n.get("experience");
    if (e != null && !e.isNull()) {
      Map<OccupationCode, Integer> by = new LinkedHashMap<>();
      e.get("byOccupation")
          .fields()
          .forEachRemaining(f -> by.put(new OccupationCode(f.getKey()), f.getValue().asInt()));
      experience = new ExperienceSummary(e.get("totalYears").asInt(), by);
    }
    Set<TrainingProgramCode> training = new LinkedHashSet<>();
    n.get("trainingPrograms").forEach(t -> training.add(new TrainingProgramCode(t.asText())));
    Set<WorkArrangement> arrangements = new LinkedHashSet<>();
    n.get("arrangements").forEach(a -> arrangements.add(WorkArrangement.valueOf(a.asText())));
    return new SeekerMatchingProfile(
        readSkills(n.get("skills")),
        readEducation(n.get("educationLevel")),
        training,
        experience,
        readLocations(n.get("locations")),
        readSalary(n.get("salary")),
        arrangements);
  }

  // ------------------------------------------------------------------ job profile

  String write(JobRequirementProfile p) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    if (p.occupation() == null) {
      n.putNull("occupation");
    } else {
      n.put("occupation", p.occupation().value());
    }
    n.set("requiredSkills", skills(p.requiredSkills()));
    n.set("educationLevel", education(p.educationLevel()));
    ArrayNode training = n.putArray("trainingPrograms");
    p.trainingPrograms().stream().map(TrainingProgramCode::value).sorted().forEach(training::add);
    if (p.experienceRange() == null) {
      n.putNull("experienceRange");
    } else {
      ObjectNode r = n.putObject("experienceRange");
      putInt(r, "min", p.experienceRange().minYears());
      putInt(r, "max", p.experienceRange().maxYears());
    }
    n.set("location", location(p.location()));
    if (p.workArrangement() == null) {
      n.putNull("workArrangement");
    } else {
      n.put("workArrangement", p.workArrangement().name());
    }
    n.set("salary", salary(p.salaryRange()));
    if (p.genderRequirement() == null) {
      n.putNull("genderRequirement");
    } else {
      n.put("genderRequirement", p.genderRequirement().name());
    }
    return json(n);
  }

  JobRequirementProfile readJob(String json) {
    JsonNode n = tree(json);
    JsonNode occ = n.get("occupation");
    JsonNode r = n.get("experienceRange");
    ExperienceRange range =
        r == null || r.isNull()
            ? null
            : new ExperienceRange(intOrNull(r.get("min")), intOrNull(r.get("max")));
    Set<TrainingProgramCode> training = new LinkedHashSet<>();
    n.get("trainingPrograms").forEach(t -> training.add(new TrainingProgramCode(t.asText())));
    JsonNode g = n.get("genderRequirement");
    JsonNode w = n.get("workArrangement");
    return new JobRequirementProfile(
        occ == null || occ.isNull() ? null : new OccupationCode(occ.asText()),
        readSkills(n.get("requiredSkills")),
        readEducation(n.get("educationLevel")),
        training,
        range,
        readLocation(n.get("location")),
        w == null || w.isNull() ? null : WorkArrangement.valueOf(w.asText()),
        readSalary(n.get("salary")),
        g == null || g.isNull() ? null : GenderRequirement.valueOf(g.asText()));
  }

  // ------------------------------------------------------------------ preference

  String write(JobPreference p) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    ArrayNode types = n.putArray("jobTypes");
    p.jobTypes().stream().map(Enum::name).sorted().forEach(types::add);
    ArrayNode industries = n.putArray("industryCodes");
    p.industryCodes().stream().sorted().forEach(industries::add);
    n.set("locations", locations(p.locations()));
    n.set("salary", salary(p.salaryRange()));
    ArrayNode arrangements = n.putArray("arrangements");
    p.workArrangements().stream().map(Enum::name).sorted().forEach(arrangements::add);
    return json(n);
  }

  JobPreference readPreference(String json) {
    JsonNode n = tree(json);
    Set<ContractType> types = new LinkedHashSet<>();
    n.get("jobTypes").forEach(t -> types.add(ContractType.valueOf(t.asText())));
    Set<String> industries = new LinkedHashSet<>();
    n.get("industryCodes").forEach(t -> industries.add(t.asText()));
    Set<WorkArrangement> arrangements = new LinkedHashSet<>();
    n.get("arrangements").forEach(a -> arrangements.add(WorkArrangement.valueOf(a.asText())));
    return new JobPreference(
        types,
        industries,
        readLocations(n.get("locations")),
        readSalary(n.get("salary")),
        arrangements);
  }

  // ------------------------------------------------------------------ match

  String write(MatchScore score) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    ObjectNode b = n.putObject("criteria");
    for (CriterionResult r : score.breakdown().values()) {
      ObjectNode c = b.putObject(r.criterion().name());
      c.put("status", r.status().name());
      putInt(c, "score", r.score());
    }
    return json(n);
  }

  MatchScore readScore(int overall, String json) {
    JsonNode b = tree(json).get("criteria");
    Map<MatchingCriterion, CriterionResult> breakdown = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion criterion : MatchingCriterion.values()) {
      JsonNode c = b.get(criterion.name());
      breakdown.put(
          criterion,
          new CriterionResult(
              criterion,
              CriterionStatus.valueOf(c.get("status").asText()),
              intOrNull(c.get("score"))));
    }
    return new MatchScore(overall, breakdown);
  }

  String write(FitInsight insight) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    n.put("overallFit", insight.overallFit().name());
    n.set("strengths", items(insight.strengths()));
    n.set("gaps", items(insight.gaps()));
    return json(n);
  }

  FitInsight readInsight(String json) {
    JsonNode n = tree(json);
    return new FitInsight(
        readItems(n.get("strengths")),
        readItems(n.get("gaps")),
        OverallFit.valueOf(n.get("overallFit").asText()));
  }

  private ArrayNode items(List<InsightItem> items) {
    ArrayNode a = mapper.createArrayNode();
    for (InsightItem i : items) {
      ObjectNode o = a.addObject();
      o.put("criterion", i.criterion().name());
      if (i.skillCode() == null) {
        o.putNull("skill");
      } else {
        o.put("skill", i.skillCode().value());
      }
      if (i.trainingProgram() == null) {
        o.putNull("training");
      } else {
        o.put("training", i.trainingProgram().value());
      }
    }
    return a;
  }

  private static List<InsightItem> readItems(JsonNode n) {
    List<InsightItem> out = new ArrayList<>();
    n.forEach(o -> {
      JsonNode skill = o.get("skill");
      JsonNode training = o.get("training");
      out.add(
          new InsightItem(
              MatchingCriterion.valueOf(o.get("criterion").asText()),
              skill == null || skill.isNull() ? null : new SkillCode(skill.asText()),
              training == null || training.isNull()
                  ? null
                  : new TrainingProgramCode(training.asText())));
    });
    return out;
  }

  // ------------------------------------------------------------------ policy, recommendation

  String write(MatchingWeights weights) {
    ObjectNode n = mapper.createObjectNode();
    for (MatchingCriterion c : MatchingCriterion.values()) {
      n.put(c.name(), weights.weightOf(c).toPlainString());
    }
    return json(n);
  }

  MatchingWeights readWeights(String json) {
    JsonNode n = tree(json);
    Map<MatchingCriterion, BigDecimal> values = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      values.put(c, new BigDecimal(n.get(c.name()).asText()));
    }
    return new MatchingWeights(values);
  }

  String writeCriteria(List<MatchingCriterion> criteria) {
    ArrayNode a = mapper.createArrayNode();
    criteria.forEach(c -> a.add(c.name()));
    return json(a);
  }

  List<MatchingCriterion> readCriteria(String json) {
    List<MatchingCriterion> out = new ArrayList<>();
    tree(json).forEach(c -> out.add(MatchingCriterion.valueOf(c.asText())));
    return out;
  }

  // ------------------------------------------------------------------ shared pieces

  private ArrayNode skills(Set<WeightedSkill> skills) {
    ArrayNode a = mapper.createArrayNode();
    skills.stream()
        .sorted(java.util.Comparator.comparing(s -> s.code().value()))
        .forEach(s -> {
          ObjectNode o = a.addObject();
          o.put("code", s.code().value());
          o.put("importance", s.importance().name());
          o.put("type", s.type().name());
        });
    return a;
  }

  private static Set<WeightedSkill> readSkills(JsonNode n) {
    Set<WeightedSkill> out = new LinkedHashSet<>();
    n.forEach(o ->
        out.add(
            new WeightedSkill(
                new SkillCode(o.get("code").asText()),
                SkillImportance.valueOf(o.get("importance").asText()),
                SkillType.valueOf(o.get("type").asText()))));
    return out;
  }

  private JsonNode education(EducationLevel level) {
    if (level == null) {
      return mapper.nullNode();
    }
    ObjectNode o = mapper.createObjectNode();
    o.put("code", level.code());
    o.put("rank", level.rank());
    return o;
  }

  private static EducationLevel readEducation(JsonNode n) {
    return n == null || n.isNull()
        ? null
        : new EducationLevel(n.get("code").asText(), n.get("rank").asInt());
  }

  private JsonNode location(Location l) {
    if (l == null) {
      return mapper.nullNode();
    }
    ObjectNode o = mapper.createObjectNode();
    o.put("governorate", l.governorateCode());
    if (l.localityCode() == null) {
      o.putNull("locality");
    } else {
      o.put("locality", l.localityCode());
    }
    return o;
  }

  private static Location readLocation(JsonNode n) {
    if (n == null || n.isNull()) {
      return null;
    }
    JsonNode loc = n.get("locality");
    return new Location(
        n.get("governorate").asText(), loc == null || loc.isNull() ? null : loc.asText());
  }

  private ArrayNode locations(Set<Location> locations) {
    ArrayNode a = mapper.createArrayNode();
    locations.stream()
        .sorted(
            java.util.Comparator.comparing(Location::governorateCode)
                .thenComparing(l -> String.valueOf(l.localityCode())))
        .forEach(l -> a.add(location(l)));
    return a;
  }

  private static Set<Location> readLocations(JsonNode n) {
    Set<Location> out = new LinkedHashSet<>();
    n.forEach(l -> out.add(readLocation(l)));
    return out;
  }

  private JsonNode salary(SalaryRange s) {
    if (s == null) {
      return mapper.nullNode();
    }
    ObjectNode o = mapper.createObjectNode();
    if (s.min() == null) {
      o.putNull("min");
    } else {
      o.put("min", s.min().toPlainString());
    }
    if (s.max() == null) {
      o.putNull("max");
    } else {
      o.put("max", s.max().toPlainString());
    }
    o.put("currency", s.currency().getCurrencyCode());
    return o;
  }

  private static SalaryRange readSalary(JsonNode n) {
    if (n == null || n.isNull()) {
      return null;
    }
    JsonNode min = n.get("min");
    JsonNode max = n.get("max");
    return new SalaryRange(
        min == null || min.isNull() ? null : new BigDecimal(min.asText()),
        max == null || max.isNull() ? null : new BigDecimal(max.asText()),
        Currency.getInstance(n.get("currency").asText()));
  }

  private static void putInt(ObjectNode n, String name, Integer v) {
    if (v == null) {
      n.putNull(name);
    } else {
      n.put(name, v);
    }
  }

  private static Integer intOrNull(JsonNode n) {
    return n == null || n.isNull() ? null : n.asInt();
  }

  private String json(JsonNode n) {
    try {
      return mapper.writeValueAsString(n);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("json cannot be written", e);
    }
  }

  private JsonNode tree(String json) {
    try {
      return mapper.readTree(json);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("json cannot be read", e);
    }
  }
}
