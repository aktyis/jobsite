package org.jobsite.employer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Review S7: over-long free text is EMPLOYER_FIELD_INVALID, at most the column size passes. */
class FieldLimitsTest {

  private static String chars(int n) {
    return "x".repeat(n);
  }

  private static void assertInvalid(Result<?> r, String field) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("EMPLOYER_FIELD_INVALID");
    assertThat(r.error().message()).contains("'" + field + "'");
  }

  @Test
  void checkAllowsNullAndTheLimitAndTrimsFirst() {
    assertThat(FieldLimits.check("f", null, 3).isSuccess()).isTrue();
    assertThat(FieldLimits.check("f", "abc", 3).isSuccess()).isTrue();
    assertThat(FieldLimits.check("f", "  abc  ", 3).isSuccess()).isTrue();
    assertInvalid(FieldLimits.check("f", "abcd", 3), "f");
  }

  @Test
  void theLimitsMatchThePackageColumns() {
    assertThat(
            new int[] {
              FieldLimits.NAME,
              FieldLimits.DISPLAY_NAME,
              FieldLimits.DESCRIPTION,
              FieldLimits.INDUSTRY_CODE,
              FieldLimits.COMPANY_SIZE_CODE,
              FieldLimits.GOVERNORATE,
              FieldLimits.LOCALITY,
              FieldLimits.ADDRESS_LINE,
              FieldLimits.WEBSITE,
              FieldLimits.STATUS_REASON,
              FieldLimits.DECISION_REASON
            })
        .containsExactly(200, 200, 5000, 64, 32, 64, 128, 256, 2048, 500, 1000);
  }

  @Test
  void aProfileAtEveryLimitPasses() {
    assertThat(
            FieldLimits.checkProfile(
                    chars(200),
                    new UserText(chars(5000), Language.EN),
                    chars(64),
                    chars(32),
                    new Address(chars(64), chars(128), chars(256)),
                    URI.create("https://a.test/" + chars(2048 - 15)))
                .isSuccess())
        .isTrue();
    assertThat(FieldLimits.checkProfile(null, null, null, null, null, null).isSuccess()).isTrue();
  }

  @ParameterizedTest
  @CsvSource({
    "name",
    "description",
    "industry",
    "companySize",
    "governorate",
    "locality",
    "addressLine",
    "website"
  })
  void eachProfileFieldOneOverItsLimitFails(String field) {
    String name = field.equals("name") ? chars(201) : "Acme";
    UserText description =
        new UserText(field.equals("description") ? chars(5001) : "ok", Language.EN);
    String industry = field.equals("industry") ? chars(65) : "IT";
    String size = field.equals("companySize") ? chars(33) : "S";
    Address address =
        new Address(
            field.equals("governorate") ? chars(65) : "Gaza",
            field.equals("locality") ? chars(129) : "Rimal",
            field.equals("addressLine") ? chars(257) : "Street 1");
    URI website =
        URI.create("https://a.test/" + (field.equals("website") ? chars(2048 - 14) : "x"));

    assertInvalid(
        FieldLimits.checkProfile(name, description, industry, size, address, website), field);
  }

  @Test
  void endActivityAndRevokeReasonsAreLimitedTo500() {
    UserAccountId owner = new UserAccountId(UUID.randomUUID());
    Employer e = Employers.active(owner);
    assertInvalid(e.ban(chars(501), Employers.T0), "reason");
    assertInvalid(e.deactivate(chars(501), Employers.T0), "reason");
    assertThat(e.status()).isEqualTo(EmployerStatus.ACTIVE);
    assertThat(e.deactivate(chars(500), Employers.T0).isSuccess()).isTrue();

    Employer v = Employers.active(owner);
    v.markVerified(
        VerificationMethod.AUTO, new VerificationRequestId(UUID.randomUUID()), Employers.T0);
    assertInvalid(v.revokeVerification(chars(501), Employers.T0), "reason");
    assertThat(v.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(v.revokeVerification(chars(500), Employers.T0).isSuccess()).isTrue();
  }

  @Test
  void rejectReasonAndContactNoteAreLimitedTo1000() {
    UserAccountId officer = new UserAccountId(UUID.randomUUID());
    VerificationRequest r =
        VerificationRequest.open(
            new VerificationRequestId(UUID.randomUUID()),
            new org.jobsite.buildingblocks.sharedkernel.EmployerId(UUID.randomUUID()),
            Employers.T0);
    r.recordAutoCheckResult(
        new RegistryCheckResult(
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            CheckOutcome.UNAVAILABLE,
            Employers.T0),
        Employers.T0);

    assertInvalid(r.markContacted(officer, chars(1001), Employers.T0), "note");
    assertInvalid(r.reject(officer, chars(1001), Employers.T0), "reason");
    assertThat(r.state()).isEqualTo(VerificationState.MANUAL_REVIEW);
    assertThat(r.markContacted(officer, chars(1000), Employers.T0).isSuccess()).isTrue();
    assertThat(r.reject(officer, chars(1000), Employers.T0).isSuccess()).isTrue();
  }
}
