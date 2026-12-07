package org.jobsite.taxonomy.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.SkillType;

/** {@link ProposalData} ⇄ the JSON of {@code proposed_change.data} ({@code kind} discriminator). */
final class ProposalDataJson {

  private final ObjectMapper json;

  ProposalDataJson(ObjectMapper json) {
    this.json = Objects.requireNonNull(json, "json");
  }

  String write(ProposalData data) {
    ObjectNode n = json.createObjectNode();
    switch (data) {
      case ProposalData.AddSkill a -> {
        n.put("kind", "AddSkill");
        label(n, a.label());
        n.put("skillType", a.type().name());
        terms(n, a.synonyms());
        n.put("externalRef", a.externalRef() == null ? null : a.externalRef().toString());
      }
      case ProposalData.RenameItem r -> {
        n.put("kind", "RenameItem");
        label(n, r.label());
      }
      case ProposalData.ChangeSynonyms c -> {
        n.put("kind", "ChangeSynonyms");
        terms(n, c.synonyms());
      }
      case ProposalData.RetireItem r -> {
        n.put("kind", "RetireItem");
        n.put("replacedBy", r.replacedBy());
      }
      case ProposalData.AddOccupation a -> {
        n.put("kind", "AddOccupation");
        label(n, a.label());
        n.put("parent", a.parent() == null ? null : a.parent().value());
        n.put("externalRef", a.externalRef() == null ? null : a.externalRef().toString());
      }
      case ProposalData.AddTrainingProgram a -> {
        n.put("kind", "AddTrainingProgram");
        label(n, a.label());
        n.put("provider", a.provider());
      }
      case ProposalData.AddReferenceItem a -> {
        n.put("kind", "AddReferenceItem");
        label(n, a.label());
        n.put("order", a.order());
        n.set("attributes", json.valueToTree(new TreeMap<>(a.attributes())));
      }
      case ProposalData.ChangeReferenceItem c -> {
        n.put("kind", "ChangeReferenceItem");
        if (c.order() == null) {
          n.putNull("order");
        } else {
          n.put("order", c.order());
        }
        if (c.attributes() == null) {
          n.putNull("attributes");
        } else {
          n.set("attributes", json.valueToTree(new TreeMap<>(c.attributes())));
        }
      }
    }
    try {
      return json.writeValueAsString(n);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot write proposal data", e);
    }
  }

  ProposalData read(String text) {
    JsonNode n;
    try {
      n = json.readTree(text);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("unreadable proposal data", e);
    }
    String kind = n.path("kind").asText();
    return switch (kind) {
      case "AddSkill" ->
          new ProposalData.AddSkill(
              label(n), SkillType.valueOf(n.path("skillType").asText()), terms(n), uri(n));
      case "RenameItem" -> new ProposalData.RenameItem(label(n));
      case "ChangeSynonyms" -> new ProposalData.ChangeSynonyms(terms(n));
      case "RetireItem" -> new ProposalData.RetireItem(text(n, "replacedBy"));
      case "AddOccupation" -> {
        String parent = text(n, "parent");
        yield new ProposalData.AddOccupation(
            label(n), parent == null ? null : new OccupationCode(parent), uri(n));
      }
      case "AddTrainingProgram" ->
          new ProposalData.AddTrainingProgram(label(n), text(n, "provider"));
      case "AddReferenceItem" ->
          new ProposalData.AddReferenceItem(label(n), n.path("order").asInt(), attributes(n));
      case "ChangeReferenceItem" ->
          new ProposalData.ChangeReferenceItem(
              n.path("order").isNull() || n.path("order").isMissingNode()
                  ? null
                  : n.path("order").asInt(),
              n.path("attributes").isNull() || n.path("attributes").isMissingNode()
                  ? null
                  : attributes(n));
      default -> throw new IllegalStateException("unknown proposal kind " + kind);
    };
  }

  private static void label(ObjectNode n, LocalizedText label) {
    n.put("labelAr", label.ar());
    n.put("labelEn", label.en());
  }

  private void terms(ObjectNode n, Set<LocalizedTerm> terms) {
    ArrayNode a = n.putArray("synonyms");
    terms.stream()
        .sorted(
            java.util.Comparator.comparing((LocalizedTerm t) -> t.language().name())
                .thenComparing(LocalizedTerm::term))
        .forEach(t -> a.addObject().put("language", t.language().name()).put("term", t.term()));
  }

  private static LocalizedText label(JsonNode n) {
    return new LocalizedText(n.path("labelAr").asText(), n.path("labelEn").asText());
  }

  private static Set<LocalizedTerm> terms(JsonNode n) {
    List<LocalizedTerm> out = new ArrayList<>();
    for (JsonNode t : n.path("synonyms")) {
      out.add(
          new LocalizedTerm(
              Language.valueOf(t.path("language").asText()), t.path("term").asText()));
    }
    return LocalizedTerm.distinct(out);
  }

  private static URI uri(JsonNode n) {
    String s = text(n, "externalRef");
    return s == null ? null : URI.create(s);
  }

  private static String text(JsonNode n, String field) {
    JsonNode v = n.path(field);
    return v.isNull() || v.isMissingNode() ? null : v.asText();
  }

  private static Map<String, String> attributes(JsonNode n) {
    Map<String, String> out = new LinkedHashMap<>();
    n.path("attributes").properties().forEach(e -> out.put(e.getKey(), e.getValue().asText()));
    return out;
  }
}
