package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;
import org.jobsite.cvjobanalysis.domain.port.SectionSpan;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;

/**
 * Phase 1 language model (Q-BC09-P06): deterministic heading rules for Arabic and English. A
 * heading is a line of its own (case-insensitive, optional trailing colon); every non-blank line
 * below it is one mention of that section with confidence 85; SKILL lines are split at commas,
 * semicolons and Arabic commas. Nothing is invented: text without a heading has no mention.
 */
public final class RuleBasedLanguageModel implements LanguageModel {

  static final int CONFIDENCE = 85;

  private static final java.util.regex.Pattern WORDS =
      java.util.regex.Pattern.compile("[^\\p{L}]+");

  private static final Map<String, FieldSection> HEADINGS = headings();

  private static final Set<String> ENGLISH_STOP_WORDS =
      Set.of(
          "the", "and", "of", "to", "in", "is", "for", "with", "at", "on", "by", "this", "that",
          "it", "are", "was", "as", "an", "be", "or");

  @Override
  public Result<LanguageAnalysis> analyze(String text, Language hint) {
    List<EntityMention> mentions = new ArrayList<>();
    List<SectionSpan> spans = new ArrayList<>();
    FieldSection current = null;
    int spanStart = 0;
    int offset = 0;
    for (String rawLine : text.split("\n", -1)) {
      String line = rawLine.strip();
      FieldSection heading = line.isEmpty() ? null : HEADINGS.get(headingKey(line));
      if (heading != null) {
        if (current != null) {
          spans.add(new SectionSpan(current, spanStart, offset));
        }
        current = heading;
        spanStart = offset;
      } else if (current != null && !line.isEmpty()) {
        int lineStart = offset + rawLine.indexOf(line);
        if (current == FieldSection.SKILL) {
          addSkills(mentions, line, lineStart);
        } else {
          mentions.add(new EntityMention(current, line, lineStart, CONFIDENCE));
        }
      }
      offset += rawLine.length() + 1;
    }
    if (current != null) {
      spans.add(new SectionSpan(current, spanStart, text.length()));
    }
    return Result.success(new LanguageAnalysis(dominantLanguage(text), spans, mentions));
  }

  private static void addSkills(List<EntityMention> mentions, String line, int lineStart) {
    int from = 0;
    for (int i = 0; i <= line.length(); i++) {
      if (i == line.length()
          || line.charAt(i) == ','
          || line.charAt(i) == ';'
          || line.charAt(i) == '\u060C') {
        String piece = line.substring(from, i);
        String item = piece.strip();
        if (!item.isEmpty()) {
          mentions.add(
              new EntityMention(
                  FieldSection.SKILL, item, lineStart + from + piece.indexOf(item), CONFIDENCE));
        }
        from = i + 1;
      }
    }
  }

  private static String headingKey(String line) {
    String s = line;
    while (s.endsWith(":") || s.endsWith("\uFF1A")) {
      s = s.substring(0, s.length() - 1).strip();
    }
    return TextSimilarity.canonical(s).toLowerCase(Locale.ROOT);
  }

  /**
   * Arabic-script letters above 50 percent: AR; else at least 3 English stop words: EN; else null.
   */
  static Language dominantLanguage(String text) {
    long letters = 0;
    long arabic = 0;
    for (int i = 0; i < text.length(); ) {
      int cp = text.codePointAt(i);
      i += Character.charCount(cp);
      if (Character.isLetter(cp)) {
        letters++;
        if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.ARABIC) {
          arabic++;
        }
      }
    }
    if (letters > 0 && arabic * 2 > letters) {
      return Language.AR;
    }
    int stop = 0;
    for (String word : WORDS.splitAsStream(text.toLowerCase(Locale.ROOT)).toList()) {
      if (ENGLISH_STOP_WORDS.contains(word)) {
        stop++;
      }
    }
    return stop >= 3 ? Language.EN : null;
  }

  private static Map<String, FieldSection> headings() {
    Map<String, FieldSection> m = new java.util.HashMap<>();
    put(
        m,
        FieldSection.PERSONAL,
        "personal",
        "personal information",
        "personal details",
        "profile",
        "about me",
        "المعلومات الشخصية",
        "البيانات الشخصية",
        "معلومات شخصية",
        "نبذة عني");
    put(
        m,
        FieldSection.CONTACT,
        "contact",
        "contact information",
        "contact details",
        "الاتصال",
        "معلومات الاتصال",
        "التواصل",
        "بيانات الاتصال");
    put(
        m,
        FieldSection.EDUCATION,
        "education",
        "academic background",
        "qualifications",
        "التعليم",
        "المؤهلات العلمية",
        "المؤهلات",
        "التعليم والمؤهلات");
    put(
        m,
        FieldSection.EXPERIENCE,
        "experience",
        "work experience",
        "employment history",
        "الخبرة",
        "الخبرات",
        "الخبرة العملية",
        "الخبرات العملية");
    put(
        m,
        FieldSection.SKILL,
        "skills",
        "skill",
        "technical skills",
        "key skills",
        "المهارات",
        "مهارات",
        "المهارات التقنية");
    put(
        m,
        FieldSection.CERTIFICATION,
        "certifications",
        "certification",
        "certificates",
        "courses",
        "الشهادات",
        "الدورات",
        "الشهادات والدورات");
    put(
        m,
        FieldSection.ACHIEVEMENT,
        "achievements",
        "achievement",
        "awards",
        "الإنجازات",
        "الانجازات",
        "الجوائز");
    return m;
  }

  private static void put(Map<String, FieldSection> m, FieldSection section, String... names) {
    for (String n : names) {
      m.put(TextSimilarity.canonical(n), section);
    }
  }
}
