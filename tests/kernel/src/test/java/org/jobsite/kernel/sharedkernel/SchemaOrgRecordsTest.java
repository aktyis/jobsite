package org.jobsite.kernel.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.2.1: Schema.org Published Language records (K-08). */
@Tag("KERNEL")
class SchemaOrgRecordsTest {

  private static CanonicalJobPosting posting(List<String> employmentType, List<String> skills) {
    return new CanonicalJobPosting(
        "Backend developer",
        "Builds services.",
        Language.EN,
        LocalDate.of(2026, 11, 30),
        LocalDate.of(2026, 12, 31),
        employmentType,
        "Example Co",
        new CanonicalLocation("RAMALLAH", "BIREH"),
        null,
        "2512",
        skills,
        "BACHELOR",
        1,
        3,
        new BigDecimal("3000"),
        new BigDecimal("4500"),
        "ILS",
        2,
        URI.create("https://partner.example/jobs/42"),
        "EXT-42");
  }

  private static CanonicalJobPosting allNull() {
    return new CanonicalJobPosting(
        null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, null, null);
  }

  @Test
  @DisplayName(
      "T-KRN-95 K-08 CanonicalJobPosting does no business validation (all-null fields are accepted)")
  void noValidation() {
    CanonicalJobPosting empty = allNull();

    assertThat(empty.title()).isNull();
    assertThat(empty.jobLocation()).isNull();
    assertThat(empty.validThrough()).isNull();
  }

  @Test
  @DisplayName(
      "T-KRN-96 K-08 CanonicalJobPosting accepts values that violate compliance rules (e.g. validThrough before datePosted, min > max)")
  void noComplianceRules() {
    CanonicalJobPosting odd =
        new CanonicalJobPosting(
            "",
            " ",
            Language.AR,
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 1, 1),
            List.of("NOT_A_SCHEMA_ORG_VALUE"),
            null,
            null,
            "TELECOMMUTE",
            null,
            List.of(),
            null,
            9,
            1,
            new BigDecimal("-5"),
            new BigDecimal("-10"),
            "XYZ",
            -1,
            null,
            null);

    assertThat(odd.experienceMinYears()).isEqualTo(9);
    assertThat(odd.baseSalaryMin()).isEqualByComparingTo("-5");
  }

  @Test
  @DisplayName("T-KRN-97 K-08 null list components become empty lists")
  void nullListsBecomeEmpty() {
    CanonicalJobPosting empty = allNull();

    assertThat(empty.employmentType()).isNotNull().isEmpty();
    assertThat(empty.skills()).isNotNull().isEmpty();
  }

  @Test
  @DisplayName(
      "T-KRN-98 K-08 list components are defensive copies (later changes to the source list are not visible)")
  void listsAreCopied() {
    List<String> employmentType = new ArrayList<>(List.of("FULL_TIME"));
    List<String> skills = new ArrayList<>(List.of("S1", "S2"));
    CanonicalJobPosting job = posting(employmentType, skills);

    employmentType.add("PART_TIME");
    skills.clear();

    assertThat(job.employmentType()).containsExactly("FULL_TIME");
    assertThat(job.skills()).containsExactly("S1", "S2");
  }

  @Test
  @DisplayName("T-KRN-99 K-08 list components are unmodifiable")
  void listsAreUnmodifiable() {
    CanonicalJobPosting job = posting(new ArrayList<>(List.of("FULL_TIME")), new ArrayList<>());

    assertThatThrownBy(() -> job.employmentType().add("PART_TIME"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> job.skills().add("S9"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> allNull().skills().add("S9"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("T-KRN-100 K-08 CanonicalJobPosting and CanonicalLocation are value-equal")
  void valueEquality() {
    CanonicalJobPosting a = posting(List.of("FULL_TIME"), List.of("S1"));
    CanonicalJobPosting b =
        posting(new ArrayList<>(List.of("FULL_TIME")), new ArrayList<>(List.of("S1")));

    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    assertThat(a).isNotEqualTo(posting(List.of("PART_TIME"), List.of("S1")));
    assertThat(allNull()).isEqualTo(allNull());
    assertThat(new CanonicalLocation("RAMALLAH", null))
        .isEqualTo(new CanonicalLocation("RAMALLAH", null))
        .isNotEqualTo(new CanonicalLocation("RAMALLAH", "BIREH"));
    assertThat(new CanonicalLocation(null, null).governorate()).isNull();
  }
}
