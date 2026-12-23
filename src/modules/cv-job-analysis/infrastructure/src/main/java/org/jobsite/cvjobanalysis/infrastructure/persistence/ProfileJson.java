package org.jobsite.cvjobanalysis.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.ExclusionReason;
import org.jobsite.cvjobanalysis.domain.model.ExperienceSummary;
import org.jobsite.cvjobanalysis.domain.model.GenderRequirement;
import org.jobsite.cvjobanalysis.domain.model.InferredField;
import org.jobsite.cvjobanalysis.domain.model.JobRequirementProfile;
import org.jobsite.cvjobanalysis.domain.model.LanguageProficiency;
import org.jobsite.cvjobanalysis.domain.model.ProfileItemType;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;

/**
 * Hand-written, versioned JSON shape ({@code "schema":1}) of the profile columns (package section
 * 11).
 */
final class ProfileJson {

  static final int SCHEMA = 1;

  private final ObjectMapper mapper;

  ProfileJson(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  // ------------------------------------------------------------------ seeker

  String write(SeekerMatchingProfile p) {
    ObjectNode n = mapper.createObjectNode();
    n.put("schema", SCHEMA);
    n.set("skills", skills(p.normalizedSkills()));
    n.set("educationLevel", education(p.educationLevel()));
    ArrayNode training = n.putArray("trainingPrograms");
    p.trainingPrograms().forEach(t -> training.add(t.value()));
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
    p.workArrangements().forEach(a -> arrangements.add(a.name()));
    n.set("languages", languages(p.languages()));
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
        arrangements,
        readLanguages(n.get("languages")));
  }

  // ------------------------------------------------------------------ job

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
    p.trainingPrograms().forEach(t -> training.add(t.value()));
    if (p.experienceRange() == null) {
      n.putNull("experienceRange");
    } else {
      ObjectNode r = n.putObject("experienceRange");
      putInt(r, "min", p.experienceRange().minYears());
      putInt(r, "max", p.experienceRange().maxYears());
    }
    n.set("location", location(p.location()));
    n.put("workArrangement", p.workArrangement().name());
    n.set("salary", salary(p.salaryRange()));
    n.set("languages", languages(p.languages()));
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
    return new JobRequirementProfile(
        occ == null || occ.isNull() ? null : new OccupationCode(occ.asText()),
        readSkills(n.get("requiredSkills")),
        readEducation(n.get("educationLevel")),
        training,
        range,
        readLocation(n.get("location")),
        WorkArrangement.valueOf(n.get("workArrangement").asText()),
        readSalary(n.get("salary")),
        readLanguages(n.get("languages")),
        g == null || g.isNull() ? null : GenderRequirement.valueOf(g.asText()));
  }

  // ------------------------------------------------------------------ shared

  String writeExcluded(List<ExcludedProfileItem> items) {
    ArrayNode a = mapper.createArrayNode();
    for (ExcludedProfileItem i : items) {
      ObjectNode o = a.addObject();
      o.put("type", i.type().name());
      o.put("value", i.value());
      o.put("reason", i.reason().name());
    }
    return json(a);
  }

  List<ExcludedProfileItem> readExcluded(String json) {
    List<ExcludedProfileItem> out = new ArrayList<>();
    tree(json)
        .forEach(o ->
            out.add(
                new ExcludedProfileItem(
                    ProfileItemType.valueOf(o.get("type").asText()),
                    o.get("value").asText(),
                    ExclusionReason.valueOf(o.get("reason").asText()))));
    return out;
  }

  String writeCodes(Set<SkillCode> codes) {
    ArrayNode a = mapper.createArrayNode();
    codes.stream().map(SkillCode::value).sorted().forEach(a::add);
    return json(a);
  }

  Set<SkillCode> readCodes(String json) {
    Set<SkillCode> out = new LinkedHashSet<>();
    tree(json).forEach(c -> out.add(new SkillCode(c.asText())));
    return out;
  }

  String writeInferred(Set<InferredField> fields) {
    ArrayNode a = mapper.createArrayNode();
    fields.stream().map(Enum::name).sorted().forEach(a::add);
    return json(a);
  }

  Set<InferredField> readInferred(String json) {
    Set<InferredField> out = new LinkedHashSet<>();
    tree(json).forEach(c -> out.add(InferredField.valueOf(c.asText())));
    return out;
  }

  private ArrayNode skills(Set<WeightedSkill> skills) {
    ArrayNode a = mapper.createArrayNode();
    for (WeightedSkill s : skills) {
      ObjectNode o = a.addObject();
      o.put("code", s.skillCode().value());
      o.put("importance", s.importance().name());
      o.put("type", s.skillType().name());
    }
    return a;
  }

  private Set<WeightedSkill> readSkills(JsonNode n) {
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
    locations.forEach(l -> a.add(location(l)));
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

  private ArrayNode languages(Set<LanguageProficiency> languages) {
    ArrayNode a = mapper.createArrayNode();
    for (LanguageProficiency l : languages) {
      ObjectNode o = a.addObject();
      o.put("language", l.language().name());
      o.put("level", l.levelCode());
    }
    return a;
  }

  private static Set<LanguageProficiency> readLanguages(JsonNode n) {
    Set<LanguageProficiency> out = new LinkedHashSet<>();
    n.forEach(o ->
        out.add(
            new LanguageProficiency(
                Language.valueOf(o.get("language").asText()), o.get("level").asText())));
    return out;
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
      throw new IllegalStateException("profile cannot be written", e);
    }
  }

  private JsonNode tree(String json) {
    try {
      return mapper.readTree(json);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("profile cannot be read", e);
    }
  }
}
