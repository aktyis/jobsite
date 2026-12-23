package org.jobsite.kernel.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Foundations §5.2: shared-kernel value objects (K-12 … K-19). */
@Tag("KERNEL")
class ValueObjectsTest {

  private static final Currency ILS = Currency.getInstance("ILS");
  private static final Currency USD = Currency.getInstance("USD");

  private static BigDecimal bd(String v) {
    return new BigDecimal(v);
  }

  @Nested
  class TaxonomyVersionTest {

    @Test
    @DisplayName(
        "T-KRN-63 K-12 TaxonomyVersion rejects values below 1 with IllegalArgumentException")
    void rejectsBelowOne() {
      assertThatThrownBy(() -> new TaxonomyVersion(0)).isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TaxonomyVersion(-5))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("T-KRN-64 K-12 next() returns value + 1")
    void nextIncrements() {
      assertThat(new TaxonomyVersion(1).next()).isEqualTo(new TaxonomyVersion(2));
      assertThat(new TaxonomyVersion(41).next().value()).isEqualTo(42L);
    }

    @Test
    @DisplayName("T-KRN-65 K-12 TaxonomyVersion is ordered by value")
    void orderedByValue() {
      TaxonomyVersion v1 = new TaxonomyVersion(1);
      TaxonomyVersion v2 = new TaxonomyVersion(2);

      assertThat(v1.compareTo(v2)).isNegative();
      assertThat(v2.compareTo(v1)).isPositive();
      assertThat(v2.compareTo(new TaxonomyVersion(2))).isZero();
      assertThat(v1).isInstanceOf(ValueObject.class);
    }
  }

  @Nested
  class LanguageTest {

    @ParameterizedTest(name = "\"{0}\" -> AR")
    @ValueSource(strings = {"ar", "AR", "Ar"})
    @DisplayName("T-KRN-66 K-13 Language.of parses ar case-insensitively")
    void parsesArabic(String input) {
      assertThat(Language.of(input)).isEqualTo(Result.success(Language.AR));
    }

    @ParameterizedTest(name = "\"{0}\" -> EN")
    @ValueSource(strings = {"en", "EN", "eN"})
    @DisplayName("T-KRN-67 K-13 Language.of parses en case-insensitively")
    void parsesEnglish(String input) {
      assertThat(Language.of(input)).isEqualTo(Result.success(Language.EN));
    }

    @ParameterizedTest(name = "\"{0}\" is unsupported")
    @ValueSource(strings = {"fr", "", "arabic", "e n"})
    @DisplayName("T-KRN-68 K-13 an unknown language returns failure COMMON_UNSUPPORTED_LANGUAGE")
    void unknownFails(String input) {
      Result<Language> result = Language.of(input);

      assertThat(result.isFailure()).isTrue();
      assertThat(result.error().code()).isEqualTo("COMMON_UNSUPPORTED_LANGUAGE");
    }

    @Test
    @DisplayName("T-KRN-69 K-13 Language is exactly AR, EN and a ValueObject")
    void closedSet() {
      assertThat(Language.values()).containsExactlyInAnyOrder(Language.AR, Language.EN);
      assertThat(Language.AR).isInstanceOf(ValueObject.class);
    }
  }

  @Nested
  class LocalizedTextTest {

    @Test
    @DisplayName("T-KRN-70 K-14 LocalizedText.of with both texts succeeds; in(AR)=ar and in(EN)=en")
    void bothPresent() {
      Result<LocalizedText> result = LocalizedText.of("nas arabi", "English text");

      assertThat(result.isSuccess()).isTrue();
      assertThat(result.value().in(Language.AR)).isEqualTo("nas arabi");
      assertThat(result.value().in(Language.EN)).isEqualTo("English text");
      assertThat(result.value()).isEqualTo(new LocalizedText("nas arabi", "English text"));
    }

    @Test
    @DisplayName(
        "T-KRN-71 K-14 a blank or missing text returns failure COMMON_LOCALIZED_TEXT_INCOMPLETE")
    void incompleteFails() {
      assertIncomplete(LocalizedText.of("nas arabi", " "));
      assertIncomplete(LocalizedText.of("", "English text"));
      assertIncomplete(LocalizedText.of(null, "English text"));
      assertIncomplete(LocalizedText.of("nas arabi", null));
    }

    @Test
    @DisplayName(
        "T-KRN-72 K-14 the canonical constructor rejects a blank text with IllegalArgumentException")
    void constructorRejects() {
      assertThatThrownBy(() -> new LocalizedText(" ", "English text"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new LocalizedText("nas arabi", ""))
          .isInstanceOf(IllegalArgumentException.class);
    }

    private void assertIncomplete(Result<LocalizedText> result) {
      assertThat(result.isFailure()).isTrue();
      assertThat(result.error().code()).isEqualTo("COMMON_LOCALIZED_TEXT_INCOMPLETE");
    }
  }

  @Nested
  class LocationTest {

    @Test
    @DisplayName(
        "T-KRN-73 K-15 Location keeps governorate and locality; locality is optional and never defaulted")
    void localityOptional() {
      Location withLocality = new Location("RAMALLAH", "BIREH");
      Location withoutLocality = new Location("RAMALLAH", null);

      assertThat(withLocality.governorateCode()).isEqualTo("RAMALLAH");
      assertThat(withLocality.localityCode()).isEqualTo("BIREH");
      assertThat(withoutLocality.localityCode()).isNull();
    }

    @Test
    @DisplayName(
        "T-KRN-74 K-15 the canonical constructor rejects a blank governorate (IllegalArgumentException; null: NPE or IAE)")
    void constructorRejectsBlankGovernorate() {
      assertThatThrownBy(() -> new Location(" ", "BIREH"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new Location(null, null))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
        "T-KRN-75 K-15 Location.of returns failure COMMON_INVALID_LOCATION for a blank governorate")
    void ofRejectsBlankGovernorate() {
      Result<Location> blank = Location.of("", "BIREH");
      Result<Location> missing = Location.of(null, null);

      assertThat(blank.isFailure()).isTrue();
      assertThat(blank.error().code()).isEqualTo("COMMON_INVALID_LOCATION");
      assertThat(missing.isFailure()).isTrue();
      assertThat(missing.error().code()).isEqualTo("COMMON_INVALID_LOCATION");
    }

    @Test
    @DisplayName(
        "T-KRN-76 K-15 Location.of accepts any non-blank governorate code (list validity is not a kernel rule)")
    void ofAcceptsUnknownCodes() {
      assertThat(Location.of("NOT_IN_ANY_LIST", null))
          .isEqualTo(Result.success(new Location("NOT_IN_ANY_LIST", null)));
    }
  }

  @Nested
  class SalaryRangeTest {

    @Test
    @DisplayName("T-KRN-77 K-16 both bounds may be empty; a null currency defaults to ILS")
    void emptyBoundsDefaultCurrency() {
      Result<SalaryRange> result = SalaryRange.of(null, null, null);

      assertThat(result.isSuccess()).isTrue();
      assertThat(result.value().min()).isNull();
      assertThat(result.value().max()).isNull();
      assertThat(result.value().currency()).isEqualTo(ILS);
    }

    @Test
    @DisplayName("T-KRN-78 K-16 either bound alone is accepted; a given currency is kept")
    void singleBound() {
      Result<SalaryRange> onlyMin = SalaryRange.of(bd("1000"), null, USD);
      Result<SalaryRange> onlyMax = SalaryRange.of(null, bd("5000"), ILS);

      assertThat(onlyMin.isSuccess()).isTrue();
      assertThat(onlyMin.value().min()).isEqualByComparingTo("1000");
      assertThat(onlyMin.value().currency()).isEqualTo(USD);
      assertThat(onlyMax.isSuccess()).isTrue();
      assertThat(onlyMax.value().max()).isEqualByComparingTo("5000");
    }

    @Test
    @DisplayName("T-KRN-79 K-16 min <= max is accepted, including min = max and zero")
    void orderedBounds() {
      assertThat(SalaryRange.of(bd("0"), bd("0"), ILS).isSuccess()).isTrue();
      assertThat(SalaryRange.of(bd("3000"), bd("3000"), ILS).isSuccess()).isTrue();
      assertThat(SalaryRange.of(bd("3000"), bd("4500.50"), ILS).isSuccess()).isTrue();
    }

    @Test
    @DisplayName(
        "T-KRN-80 K-16 negative bounds or min > max return failure COMMON_INVALID_SALARY_RANGE")
    void invalidRanges() {
      assertInvalidSalary(SalaryRange.of(bd("-1"), null, ILS));
      assertInvalidSalary(SalaryRange.of(null, bd("-0.01"), ILS));
      assertInvalidSalary(SalaryRange.of(bd("5000"), bd("4999.99"), ILS));
    }

    @Test
    @DisplayName(
        "T-KRN-81 K-16 the canonical constructor rejects invalid ranges with IllegalArgumentException")
    void constructorRejects() {
      assertThatThrownBy(() -> new SalaryRange(bd("-1"), null, ILS))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new SalaryRange(bd("10"), bd("9"), ILS))
          .isInstanceOf(IllegalArgumentException.class);
    }

    private void assertInvalidSalary(Result<SalaryRange> result) {
      assertThat(result.isFailure()).isTrue();
      assertThat(result.error().code()).isEqualTo("COMMON_INVALID_SALARY_RANGE");
    }
  }

  @Nested
  class ExperienceRangeTest {

    @Test
    @DisplayName("T-KRN-82 K-17 bounds are nullable, >= 0 and min <= max")
    void validRanges() {
      assertThat(new ExperienceRange(null, null).minYears()).isNull();
      assertThat(new ExperienceRange(0, null).minYears()).isZero();
      assertThat(new ExperienceRange(null, 3).maxYears()).isEqualTo(3);
      assertThat(new ExperienceRange(2, 2)).isEqualTo(new ExperienceRange(2, 2));
    }

    @Test
    @DisplayName(
        "T-KRN-83 K-17 the canonical constructor rejects negative bounds or min > max with IllegalArgumentException")
    void constructorRejects() {
      assertThatThrownBy(() -> new ExperienceRange(-1, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new ExperienceRange(null, -1))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new ExperienceRange(5, 3))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
        "T-KRN-84 K-17 ExperienceRange.of returns failure COMMON_INVALID_EXPERIENCE_RANGE for invalid input")
    void ofRejects() {
      assertInvalidExperience(ExperienceRange.of(-1, null));
      assertInvalidExperience(ExperienceRange.of(5, 3));
      assertThat(ExperienceRange.of(1, 4)).isEqualTo(Result.success(new ExperienceRange(1, 4)));
      assertThat(ExperienceRange.of(null, null))
          .isEqualTo(Result.success(new ExperienceRange(null, null)));
    }

    private void assertInvalidExperience(Result<ExperienceRange> result) {
      assertThat(result.isFailure()).isTrue();
      assertThat(result.error().code()).isEqualTo("COMMON_INVALID_EXPERIENCE_RANGE");
    }
  }

  @Nested
  class EducationLevelTest {

    @Test
    @DisplayName(
        "T-KRN-85 K-18 EducationLevel rejects a blank code or a negative rank (IllegalArgumentException; null code: NPE or IAE)")
    void constructorRejects() {
      assertThatThrownBy(() -> new EducationLevel(" ", 1))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new EducationLevel(null, 1))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
      assertThatThrownBy(() -> new EducationLevel("BACHELOR", -1))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("T-KRN-86 K-18 isAtLeast compares rank (equal rank counts, code is ignored)")
    void isAtLeastByRank() {
      EducationLevel diploma = new EducationLevel("DIPLOMA", 2);
      EducationLevel bachelor = new EducationLevel("BACHELOR", 3);
      EducationLevel sameRankOtherCode = new EducationLevel("TECHNICAL", 3);

      assertThat(bachelor.isAtLeast(diploma)).isTrue();
      assertThat(diploma.isAtLeast(bachelor)).isFalse();
      assertThat(bachelor.isAtLeast(sameRankOtherCode)).isTrue();
      assertThat(new EducationLevel("NONE", 0).isAtLeast(new EducationLevel("NONE", 0))).isTrue();
    }

    @Test
    @DisplayName("T-KRN-87 K-18 EducationLevel is ordered by rank")
    void orderedByRank() {
      assertThat(new EducationLevel("DIPLOMA", 2).compareTo(new EducationLevel("BACHELOR", 3)))
          .isNegative();
      assertThat(new EducationLevel("MASTER", 4).compareTo(new EducationLevel("BACHELOR", 3)))
          .isPositive();
    }
  }

  @Nested
  class ClosedSetsTest {

    @Test
    @DisplayName("T-KRN-88 K-19 WorkArrangement is exactly PHYSICAL, ONLINE, HYBRID")
    void workArrangement() {
      assertThat(WorkArrangement.values())
          .containsExactlyInAnyOrder(
              WorkArrangement.PHYSICAL, WorkArrangement.ONLINE, WorkArrangement.HYBRID);
    }

    @Test
    @DisplayName(
        "T-KRN-89 K-19 ContractType is exactly FULL_TIME, PART_TIME, TRAINING, PROJECT_BASED")
    void contractType() {
      assertThat(ContractType.values())
          .containsExactlyInAnyOrder(
              ContractType.FULL_TIME,
              ContractType.PART_TIME,
              ContractType.TRAINING,
              ContractType.PROJECT_BASED);
    }
  }
}
