package org.jobsite.kernel.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Function;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Foundations §5.2: SkillCode, OccupationCode, TrainingProgramCode (K-11, decided G-XQ-23). */
@Tag("KERNEL")
class TaxonomyCodesTest {

  record CodeType<T extends Identifier>(
      String name, Function<String, T> constructor, Function<String, Result<T>> of) {
    @Override
    public String toString() {
      return name;
    }
  }

  private static final String MAX_64 = "A" + "b".repeat(63);
  private static final String TOO_LONG_65 = "A" + "b".repeat(64);

  static Stream<CodeType<?>> types() {
    return Stream.of(
        new CodeType<>("SkillCode", SkillCode::new, SkillCode::of),
        new CodeType<>("OccupationCode", OccupationCode::new, OccupationCode::of),
        new CodeType<>("TrainingProgramCode", TrainingProgramCode::new, TrainingProgramCode::of));
  }

  static Stream<Arguments> validCodes() {
    return types()
        .flatMap(t ->
            Stream.of(
                    "2512",
                    "S1.2.3",
                    "http://data.europa.eu/esco/skill/abc-123",
                    "esco:skill/5_b",
                    "x",
                    MAX_64)
                .map(code -> Arguments.of(t, code)));
  }

  static Stream<Arguments> invalidCodes() {
    return types()
        .flatMap(t ->
            Stream.of("", "   ", "-abc", ".abc", "/abc", "ab cd", "ab#cd", "abcé", TOO_LONG_65)
                .map(code -> Arguments.of(t, code)));
  }

  static Stream<Arguments> typesOnly() {
    return types().map(Arguments::of);
  }

  @ParameterizedTest(name = "{0} accepts \"{1}\"")
  @MethodSource("validCodes")
  @DisplayName(
      "T-KRN-58 K-11 of() accepts non-blank codes of at most 64 chars matching the pattern")
  void acceptsValid(CodeType<?> type, String code) {
    Result<?> result = type.of().apply(code);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value()).isEqualTo(type.constructor().apply(code));
  }

  @ParameterizedTest(name = "{0} rejects \"{1}\"")
  @MethodSource("invalidCodes")
  @DisplayName(
      "T-KRN-59 K-11 of() returns failure COMMON_INVALID_TAXONOMY_CODE for blank, too long or malformed codes")
  void rejectsInvalid(CodeType<?> type, String code) {
    Result<?> result = type.of().apply(code);

    assertThat(result.isFailure()).isTrue();
    assertThat(result.error().code()).isEqualTo("COMMON_INVALID_TAXONOMY_CODE");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("typesOnly")
  @DisplayName("T-KRN-60 K-11 of() trims the input; equality is by the exact trimmed value")
  void trimsAndComparesExactly(CodeType<?> type) {
    Result<?> padded = type.of().apply("  S1.2  ");

    assertThat(padded.isSuccess()).isTrue();
    assertThat(padded.value()).isEqualTo(type.of().apply("S1.2").value());
    assertThat(padded.value()).isEqualTo(type.constructor().apply("S1.2"));
    assertThat(type.of().apply("s1.2").value()).isNotEqualTo(padded.value());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("typesOnly")
  @DisplayName(
      "T-KRN-61 K-11 trimming happens before the length check (64 chars plus padding is valid)")
  void trimBeforeLength(CodeType<?> type) {
    assertThat(type.of().apply("  " + MAX_64 + "  ").isSuccess()).isTrue();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("typesOnly")
  @DisplayName(
      "T-KRN-62 K-11 the canonical constructor rejects invalid codes with IllegalArgumentException")
  void constructorRejects(CodeType<?> type) {
    assertThatThrownBy(() -> type.constructor().apply("ab cd"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> type.constructor().apply(""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> type.constructor().apply(TOO_LONG_65))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
