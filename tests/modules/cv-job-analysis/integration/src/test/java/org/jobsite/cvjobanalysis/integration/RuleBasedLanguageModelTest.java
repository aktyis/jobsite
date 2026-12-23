package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.infrastructure.adapter.RuleBasedLanguageModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The Phase 1 {@code RuleBasedLanguageModel} (Q-BC09-P06, Foundations §7.3): deterministic heading
 * rules for AR and EN. The fixtures below fix the rules this suite relies on: a heading is a line
 * of its own (case-insensitive, optional trailing colon); every non-blank line under a recognised
 * heading is one mention of that section with confidence 85, SKILL lines are split at commas,
 * semicolons and Arabic commas into one mention per item; {@code position} is the character offset
 * of the mention text in the analysed text; a section without content gives no mention. Dominant
 * language: Arabic script share above 50 % is AR, else at least 3 common English stop words is EN,
 * else none ({@code null}).
 */
@Tag("BC-09")
class RuleBasedLanguageModelTest {

  private static final String EN_CV =
      String.join(
          "\n",
          "Personal",
          "Layla Haddad",
          "Contact",
          "layla.haddad@example.test",
          "Education",
          "BSc Accounting, Birzeit University",
          "Experience",
          "Accountant at Acme, responsible for the monthly reports and the audit of the accounts in the team",
          "Skills",
          "Excel, Bookkeeping",
          "");

  private final RuleBasedLanguageModel model = new RuleBasedLanguageModel();

  private static boolean has(LanguageAnalysis a, FieldSection s, String text, int confidence) {
    return a.mentions().stream()
        .anyMatch(m -> m.section() == s && m.text().equals(text) && m.confidence() == confidence);
  }

  private LanguageAnalysis analyze(String text) {
    Result<LanguageAnalysis> r = model.analyze(text, null);
    assertThat(r.isSuccess()).isTrue();
    return r.value();
  }

  @Test
  @DisplayName(
      "T-BC09-I12 Q-BC09-P06 an English CV with headings: dominant EN, one mention per line under a heading (85), skills split per item")
  void englishCv() {
    LanguageAnalysis a = analyze(EN_CV);

    assertThat(a.dominantLanguage()).isEqualTo(Language.EN);
    assertThat(has(a, FieldSection.PERSONAL, "Layla Haddad", 85)).isTrue();
    assertThat(has(a, FieldSection.CONTACT, "layla.haddad@example.test", 85)).isTrue();
    assertThat(has(a, FieldSection.EDUCATION, "BSc Accounting, Birzeit University", 85)).isTrue();
    assertThat(has(a, FieldSection.SKILL, "Excel", 85)).isTrue();
    assertThat(has(a, FieldSection.SKILL, "Bookkeeping", 85)).isTrue();
    assertThat(a.mentions())
        .extracting(EntityMention::section)
        .doesNotContain(FieldSection.CERTIFICATION, FieldSection.ACHIEVEMENT);
    assertThat(a.mentions().stream().filter(m -> m.section() == FieldSection.EXPERIENCE).count())
        .isOne();
  }

  @Test
  @DisplayName("T-BC09-I12 Q-BC09-P06 a mention's position is the character offset of its text")
  void positionsAreOffsets() {
    LanguageAnalysis a = analyze(EN_CV);

    List<EntityMention> skills =
        a.mentions().stream().filter(m -> m.section() == FieldSection.SKILL).toList();
    assertThat(skills).hasSize(2);
    for (EntityMention m : skills) {
      assertThat(EN_CV.substring(m.position())).startsWith(m.text());
    }
  }

  @Test
  @DisplayName(
      "T-BC09-A07 Q-BC09-P06 an Arabic CV with Arabic headings: dominant AR, skills split at the Arabic comma")
  void arabicCv() {
    String cv =
        String.join(
            "\n", "المهارات", "محاسبة، إكسل", "التعليم", "بكالوريوس محاسبة من جامعة بيرزيت", "");

    LanguageAnalysis a = analyze(cv);

    assertThat(a.dominantLanguage()).isEqualTo(Language.AR);
    assertThat(has(a, FieldSection.SKILL, "محاسبة", 85)).isTrue();
    assertThat(has(a, FieldSection.SKILL, "إكسل", 85)).isTrue();
    assertThat(has(a, FieldSection.EDUCATION, "بكالوريوس محاسبة من جامعة بيرزيت", 85)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC09-A06 INV-BC09-20 a French CV is neither Arabic nor English: no dominant language")
  void frenchCv() {
    String cv =
        String.join(
            "\n",
            "Compétences",
            "Comptabilité, Excel",
            "Expérience",
            "Comptable chez Acme, responsable des rapports mensuels et de la révision des comptes",
            "");

    LanguageAnalysis a = analyze(cv);

    assertThat(a.dominantLanguage()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC09-A05 nothing is invented: text without any recognised heading gives no mention")
  void noHeadingNoMention() {
    LanguageAnalysis a =
        analyze("This is the text of a letter and it is for the team in the office of the city.");

    assertThat(a.dominantLanguage()).isEqualTo(Language.EN);
    assertThat(a.mentions()).isEmpty();
  }

  @Test
  @DisplayName("T-BC09-I12 the same text always gives the same analysis")
  void deterministic() {
    assertThat(analyze(EN_CV)).isEqualTo(analyze(EN_CV));
  }

  @Test
  @DisplayName("T-BC09-I12 Q-BC09-P06 headings are case-insensitive and may end with a colon")
  void headingsAreForgiving() {
    LanguageAnalysis a = analyze("SKILLS:\nExcel\nexperience\nAccountant at Acme\n");

    assertThat(has(a, FieldSection.SKILL, "Excel", 85)).isTrue();
    assertThat(has(a, FieldSection.EXPERIENCE, "Accountant at Acme", 85)).isTrue();
  }

  @Test
  @DisplayName("T-BC09-I12 Q-BC09-P06 skill lines are also split at semicolons")
  void skillsSplitAtSemicolons() {
    LanguageAnalysis a = analyze("Skills\nExcel; Bookkeeping\n");

    assertThat(has(a, FieldSection.SKILL, "Excel", 85)).isTrue();
    assertThat(has(a, FieldSection.SKILL, "Bookkeeping", 85)).isTrue();
  }

  @Test
  @DisplayName("T-BC09-A05 Q-BC09-P06 a heading without content gives no mention")
  void emptySectionGivesNoMention() {
    LanguageAnalysis a = analyze("Skills\nExcel\nExperience\nEducation\nBSc Accounting\n");

    assertThat(a.mentions())
        .extracting(EntityMention::section)
        .doesNotContain(FieldSection.EXPERIENCE);
    assertThat(has(a, FieldSection.EDUCATION, "BSc Accounting", 85)).isTrue();
  }
}
