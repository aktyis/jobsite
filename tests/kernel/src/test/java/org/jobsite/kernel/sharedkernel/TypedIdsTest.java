package org.jobsite.kernel.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Foundations §5.2: shared-kernel typed IDs (K-10) and identity equalities (K-07). */
@Tag("KERNEL")
class TypedIdsTest {

  private static final UUID U = UUID.fromString("3f2b8c1e-5d4a-4e7b-9c0d-1a2b3c4d5e6f");

  /** One row per shared-kernel typed id: constructor, newId(IdGenerator), of(String). */
  record IdType<T extends TypedId>(
      String name,
      Function<UUID, T> constructor,
      Function<IdGenerator, T> newId,
      Function<String, Result<T>> of) {
    @Override
    public String toString() {
      return name;
    }
  }

  static Stream<Arguments> idTypes() {
    return Stream.of(
            new IdType<>("JobSeekerId", JobSeekerId::new, JobSeekerId::newId, JobSeekerId::of),
            new IdType<>("EmployerId", EmployerId::new, EmployerId::newId, EmployerId::of),
            new IdType<>("JobPostingId", JobPostingId::new, JobPostingId::newId, JobPostingId::of),
            new IdType<>("PartnerId", PartnerId::new, PartnerId::newId, PartnerId::of),
            new IdType<>("AdminId", AdminId::new, AdminId::newId, AdminId::of),
            new IdType<>("DocumentId", DocumentId::new, DocumentId::newId, DocumentId::of),
            new IdType<>(
                "UserAccountId", UserAccountId::new, UserAccountId::newId, UserAccountId::of))
        .map(Arguments::of);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-48 K-10 a typed id rejects a null value with NullPointerException")
  void nullValueThrows(IdType<?> type) {
    assertThatThrownBy(() -> type.constructor().apply(null))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-49 K-10 of(\"not-a-uuid\") returns failure COMMON_INVALID_ID")
  void ofInvalidFails(IdType<?> type) {
    Result<?> result = type.of().apply("not-a-uuid");

    assertThat(result.isFailure()).isTrue();
    assertThat(result.error().code()).isEqualTo("COMMON_INVALID_ID");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-50 K-10 of(uuid string) returns a success holding that UUID")
  void ofValidSucceeds(IdType<?> type) {
    Result<? extends TypedId> result = type.of().apply(U.toString());

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value().value()).isEqualTo(U);
    assertThat(result.value()).isEqualTo(type.constructor().apply(U));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-51 K-10 toString() returns the UUID string")
  void toStringIsUuid(IdType<?> type) {
    assertThat(type.constructor().apply(U).toString()).isEqualTo(U.toString());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-52 K-10 newId(IdGenerator) takes its UUID from the generator")
  void newIdUsesGenerator(IdType<?> type) {
    IdGenerator generator = () -> U;

    assertThat(type.newId().apply(generator).value()).isEqualTo(U);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("idTypes")
  @DisplayName("T-KRN-53 K-10 typed ids are value-equal by UUID")
  void valueEquality(IdType<?> type) {
    assertThat(type.constructor().apply(U))
        .isEqualTo(type.constructor().apply(UUID.fromString(U.toString())))
        .isNotEqualTo(type.constructor().apply(new UUID(0L, 1L)));
  }

  @Test
  @DisplayName("T-KRN-54 K-07 JobSeekerId.forUserAccount(u).value() equals u.value()")
  void jobSeekerIdForUserAccount() {
    UserAccountId account = new UserAccountId(U);

    assertThat(JobSeekerId.forUserAccount(account).value()).isEqualTo(U);
    assertThat(JobSeekerId.forUserAccount(account)).isEqualTo(new JobSeekerId(U));
  }

  @Test
  @DisplayName("T-KRN-55 K-07 AdminId.forUserAccount(u).value() equals u.value()")
  void adminIdForUserAccount() {
    UserAccountId account = new UserAccountId(U);

    assertThat(AdminId.forUserAccount(account).value()).isEqualTo(U);
    assertThat(AdminId.forUserAccount(account)).isEqualTo(new AdminId(U));
  }

  @Test
  @DisplayName("T-KRN-56 K-07 forUserAccount(null) throws NullPointerException")
  void forUserAccountNull() {
    assertThatThrownBy(() -> JobSeekerId.forUserAccount(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> AdminId.forUserAccount(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("T-KRN-57 K-07 EmployerId is separate: there is no EmployerId.forUserAccount")
  void employerIdHasNoForUserAccount() {
    assertThat(Arrays.stream(EmployerId.class.getMethods()).map(m -> m.getName()))
        .doesNotContain("forUserAccount");
  }
}
