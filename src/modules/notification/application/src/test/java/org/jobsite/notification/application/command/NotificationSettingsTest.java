package org.jobsite.notification.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.junit.jupiter.api.Test;

class NotificationSettingsTest {

  private static NotificationSettings with(
      int max, int retry, int days, int batch, Duration lease, int digest, Language lang) {
    return new NotificationSettings(max, retry, days, batch, lease, digest, 1, "JobSite", lang);
  }

  @Test
  void defaultsAreThePackageValues() {
    NotificationSettings d = NotificationSettings.DEFAULT;
    assertThat(d.maxPerUserPerDay()).isEqualTo(20);
    assertThat(d.retryMaxAttempts()).isEqualTo(5);
    assertThat(d.deletionSnapshotMaxDays()).isEqualTo(30);
    assertThat(d.deliveryBatch()).isEqualTo(50);
    assertThat(d.lease()).isEqualTo(Duration.ofMinutes(15));
    assertThat(d.digestBatch()).isEqualTo(200);
    assertThat(d.maxDigestBatches()).isEqualTo(50);
    assertThat(d.smsSenderId()).isEqualTo("JobSite");
    assertThat(d.defaultLanguage()).isEqualTo(Language.AR);
  }

  @Test
  void minimalValuesAreAccepted() {
    with(1, 1, 1, 1, Duration.ofMillis(1), 1, Language.EN);
  }

  @Test
  void invalidValuesAreRefused() {
    Duration l = Duration.ofMinutes(1);
    assertThatThrownBy(() -> with(0, 1, 1, 1, l, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 0, 1, 1, l, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 0, 1, l, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 0, l, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 1, l, 0, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 1, null, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 1, Duration.ZERO, 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 1, Duration.ofSeconds(-1), 1, Language.AR))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> with(1, 1, 1, 1, l, 1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
