package org.jobsite.taxonomy.domain.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ReferenceItem;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.TrainingProgram;

/**
 * Writes the export format (BC-02 §7, BC02-Q04): the import columns plus {@code
 * status,replaced_by}, one row per item ordered by code; synonyms {@code |}-separated; reference
 * items carry one column per declared attribute (e.g. {@code region} for {@code GOVERNORATE}).
 */
public final class TaxonomyCsvWriter {

  public static final List<String> SKILL_COLUMNS =
      List.of(
          "code",
          "label_ar",
          "label_en",
          "skill_type",
          "synonyms_ar",
          "synonyms_en",
          "external_ref");
  public static final List<String> OCCUPATION_COLUMNS =
      List.of("code", "label_ar", "label_en", "parent_code", "external_ref");
  public static final List<String> TRAINING_PROGRAM_COLUMNS =
      List.of("code", "label_ar", "label_en", "provider");
  public static final List<String> REFERENCE_ITEM_COLUMNS =
      List.of("code", "label_ar", "label_en", "order");
  public static final List<String> EXPORT_COLUMNS = List.of("status", "replaced_by");

  public void writeSkills(List<Skill> skills, Writer out) {
    write(out, with(SKILL_COLUMNS, EXPORT_COLUMNS));
    for (Skill s : sorted(skills, s -> s.code().value())) {
      write(
          out,
          List.of(
              s.code().value(),
              s.label().ar(),
              s.label().en(),
              s.skillType().name(),
              terms(s, Language.AR),
              terms(s, Language.EN),
              s.externalRef() == null ? "" : s.externalRef().toString(),
              s.status().name(),
              s.replacedBy() == null ? "" : s.replacedBy().value()));
    }
  }

  public void writeOccupations(List<Occupation> occupations, Writer out) {
    write(out, with(OCCUPATION_COLUMNS, EXPORT_COLUMNS));
    for (Occupation o : sorted(occupations, o -> o.code().value())) {
      write(
          out,
          List.of(
              o.code().value(),
              o.label().ar(),
              o.label().en(),
              o.parent() == null ? "" : o.parent().value(),
              o.externalRef() == null ? "" : o.externalRef().toString(),
              o.status().name(),
              o.replacedBy() == null ? "" : o.replacedBy().value()));
    }
  }

  public void writeTrainingPrograms(List<TrainingProgram> programs, Writer out) {
    write(out, with(TRAINING_PROGRAM_COLUMNS, EXPORT_COLUMNS));
    for (TrainingProgram t : sorted(programs, t -> t.code().value())) {
      write(
          out,
          List.of(
              t.code().value(),
              t.label().ar(),
              t.label().en(),
              t.provider() == null ? "" : t.provider(),
              t.status().name(),
              t.replacedBy() == null ? "" : t.replacedBy().value()));
    }
  }

  public void writeReferenceItems(ReferenceListKey key, List<ReferenceItem> items, Writer out) {
    List<String> attributes = key.allowedAttributes().keySet().stream().sorted().toList();
    write(out, with(with(REFERENCE_ITEM_COLUMNS, attributes), EXPORT_COLUMNS));
    for (ReferenceItem i : sorted(items, i -> i.code().value())) {
      List<String> row = new ArrayList<>();
      row.add(i.code().value());
      row.add(i.label().ar());
      row.add(i.label().en());
      row.add(Integer.toString(i.order()));
      for (String a : attributes) {
        row.add(i.attributes().getOrDefault(a, ""));
      }
      row.add(i.status().name());
      row.add("");
      write(out, row);
    }
  }

  private static String terms(Skill skill, Language language) {
    return skill.synonyms().stream()
        .filter(t -> t.language() == language)
        .map(LocalizedTerm::term)
        .sorted()
        .collect(Collectors.joining("|"));
  }

  private static <T> List<T> sorted(List<T> items, java.util.function.Function<T, String> code) {
    return items.stream().sorted(Comparator.comparing(code)).toList();
  }

  private static List<String> with(List<String> a, List<String> b) {
    List<String> all = new ArrayList<>(a);
    all.addAll(b);
    return all;
  }

  private static void write(Writer out, List<String> fields) {
    try {
      out.write(fields.stream().map(TaxonomyCsvWriter::escape).collect(Collectors.joining(",")));
      out.write('\n');
    } catch (IOException e) {
      throw new UncheckedIOException("cannot write the CSV export", e);
    }
  }

  static String escape(String field) {
    if (field.indexOf(',') >= 0
        || field.indexOf('"') >= 0
        || field.indexOf('\n') >= 0
        || field.indexOf('\r') >= 0) {
      return '"' + field.replace("\"", "\"\"") + '"';
    }
    return field;
  }
}
