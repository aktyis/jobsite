package org.jobsite.notification.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.TemplateKey;
import org.junit.jupiter.api.Test;

/** Retry back-off, address masking, SMS compliance and the template key format. */
class PoliciesTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @Test
  void backoffGrowsAndStopsAtTheLimit() {
    DeliveryRetryPolicy p = new DeliveryRetryPolicy(5);
    assertThat(p.nextAttempt(1, NOW)).contains(NOW.plus(Duration.ofMinutes(1)));
    assertThat(p.nextAttempt(2, NOW)).contains(NOW.plus(Duration.ofMinutes(5)));
    assertThat(p.nextAttempt(3, NOW)).contains(NOW.plus(Duration.ofMinutes(15)));
    assertThat(p.nextAttempt(4, NOW)).contains(NOW.plus(Duration.ofHours(1)));
    assertThat(p.nextAttempt(5, NOW)).isEmpty();
    assertThat(p.nextAttempt(6, NOW)).isEmpty();
    assertThat(p.nextAttempt(0, NOW)).contains(NOW.plus(Duration.ofMinutes(1)));
  }

  @Test
  void lowerLimitsStopEarlier() {
    DeliveryRetryPolicy p = new DeliveryRetryPolicy(3);
    assertThat(p.nextAttempt(2, NOW)).isPresent();
    assertThat(p.nextAttempt(3, NOW)).isEmpty();
  }

  @Test
  void limitMustBeOneToFive() {
    assertThatThrownBy(() -> new DeliveryRetryPolicy(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DeliveryRetryPolicy(6))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new DeliveryRetryPolicy(1).nextAttempt(1, NOW)).isEmpty();
    assertThat(new DeliveryRetryPolicy(5).nextAttempt(4, NOW))
        .contains(NOW.plus(Duration.ofHours(1)));
  }

  @Test
  void emailIsMasked() {
    assertThat(AddressMasker.mask(Channel.EMAIL, "alice@example.com")).isEqualTo("a***@e***.com");
    assertThat(AddressMasker.mask(Channel.EMAIL, "alice@localhost")).isEqualTo("a***@l***");
    assertThat(AddressMasker.mask(Channel.EMAIL, "@example.com")).isEqualTo("***");
    assertThat(AddressMasker.mask(Channel.EMAIL, "alice@")).isEqualTo("***");
    assertThat(AddressMasker.mask(Channel.EMAIL, "no-at-sign")).isEqualTo("***");
  }

  @Test
  void mobileIsMasked() {
    assertThat(AddressMasker.mask(Channel.SMS, "+966501234567")).isEqualTo("+96650*****67");
    assertThat(AddressMasker.mask(Channel.SMS, "123456789")).isEqualTo("123456*****89");
    assertThat(AddressMasker.mask(Channel.SMS, "12345678")).isEqualTo("*****");
  }

  @Test
  void blankAddressHasNoMask() {
    assertThat(AddressMasker.mask(Channel.EMAIL, null)).isNull();
    assertThat(AddressMasker.mask(Channel.SMS, " ")).isNull();
  }

  @Test
  void nonEssentialSmsGetsTheOptOutLine() {
    assertThat(SmsComplianceRule.finalizeBody("hi", false, Language.EN))
        .isEqualTo("hi Reply STOP to unsubscribe");
    assertThat(SmsComplianceRule.finalizeBody("hi", false, Language.AR))
        .startsWith("hi ")
        .contains("STOP");
    assertThat(SmsComplianceRule.finalizeBody("hi", true, Language.EN)).isEqualTo("hi");
  }

  @Test
  void templateKeyFormat() {
    assertThat(new TemplateKey("account-locked").toString()).isEqualTo("account-locked");
    assertThat(new TemplateKey("a" + "b".repeat(63)).value()).hasSize(64);
    assertThatThrownBy(() -> new TemplateKey("a" + "b".repeat(64)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TemplateKey("Upper")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TemplateKey("1abc")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TemplateKey("")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TemplateKey(null)).isInstanceOf(NullPointerException.class);
  }
}
