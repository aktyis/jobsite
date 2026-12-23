package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class ContactValuesTest {

  @Test
  void mobileAcceptsPalestinianNumbersOnly() {
    assertThat(MobileNumber.of("+970591234567").isSuccess()).isTrue();
    assertThat(MobileNumber.of("+972561234567").isSuccess()).isTrue();
    assertThat(MobileNumber.of("+970571234567").isFailure()).isTrue();
    assertThat(MobileNumber.of("0591234567").isFailure()).isTrue();
  }

  @Test
  void contactValuesNeverPrintPersonalData() {
    assertThat(MobileNumber.of("+970591234567").value().toString()).doesNotContain("1234567");
    assertThat(EmailAddress.of("lina@example.ps").value().toString()).doesNotContain("lina");
  }

  @Test
  void emailRejectsMalformedInput() {
    assertThat(EmailAddress.of("not-an-email").isFailure()).isTrue();
  }

  @Test
  void salaryRangeNeedsMinNotAboveMax() {
    Currency ils = Currency.getInstance("ILS");
    assertThat(new SalaryRange(BigDecimal.ONE, BigDecimal.TEN, ils).isValid()).isTrue();
    assertThat(new SalaryRange(BigDecimal.TEN, BigDecimal.ONE, ils).isValid()).isFalse();
  }

  @Test
  void socialLinkNeedsHttpUrl() {
    assertThat(SocialLink.of("Blog", "https://example.ps/lina").isSuccess()).isTrue();
    assertThat(SocialLink.of("Blog", "not a url").error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_URL);
  }
}
