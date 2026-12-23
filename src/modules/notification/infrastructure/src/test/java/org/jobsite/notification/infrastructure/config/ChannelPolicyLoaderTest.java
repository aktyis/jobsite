package org.jobsite.notification.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

class ChannelPolicyLoaderTest {

  private static final String CODE = "NOTIFICATION_CHANNEL_POLICY_INVALID";

  private static String yaml(NotificationType skip, String extra) {
    String rows =
        Arrays.stream(NotificationType.values())
            .filter(t -> t != skip)
            .map(t -> t.name() + ": {email: ALLOWED_ON, sms: NOT_ALLOWED, inApp: ALLOWED_ON}")
            .collect(Collectors.joining("\n"));
    return rows + "\n" + extra;
  }

  private static ChannelPolicy load(String text) {
    return ChannelPolicyLoader.load(new ByteArrayResource(text.getBytes(StandardCharsets.UTF_8)));
  }

  private static void refused(String text) {
    assertThatThrownBy(() -> load(text))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(CODE);
  }

  @Test
  void productionFileIsValid() {
    ChannelPolicy policy =
        ChannelPolicyLoader.load(new ClassPathResource("notification/channel-policy.yml"));
    for (NotificationType t : NotificationType.values()) {
      assertThat(policy.row(t).type()).isEqualTo(t);
    }
    assertThat(policy.row(NotificationType.ACCOUNT_LOCKED_ALERT).allows(Channel.SMS)).isTrue();
    assertThat(policy.row(NotificationType.NEW_MATCH).allows(Channel.SMS)).isFalse();
  }

  @Test
  void completeMinimalFileIsValid() {
    ChannelPolicy policy = load(yaml(null, ""));
    assertThat(policy.row(NotificationType.NEW_MATCH).email()).isEqualTo(ChannelMode.ALLOWED_ON);
    assertThat(policy.row(NotificationType.NEW_MATCH).mandatory()).isFalse();
  }

  @Test
  void brokenFilesStopTheStartup() {
    refused(yaml(NotificationType.NEW_MATCH, ""));
    refused(yaml(null, "NOPE: {email: ALLOWED_ON, sms: NOT_ALLOWED, inApp: ALLOWED_ON}"));
    refused(yaml(NotificationType.NEW_MATCH, "NEW_MATCH: just-text"));
    refused(yaml(NotificationType.NEW_MATCH, "NEW_MATCH: {sms: NOT_ALLOWED, inApp: ALLOWED_ON}"));
    refused(
        yaml(
            NotificationType.NEW_MATCH,
            "NEW_MATCH: {email: MAYBE, sms: NOT_ALLOWED, inApp: ALLOWED_ON}"));
    refused(
        yaml(
            NotificationType.NEW_MATCH,
            "NEW_MATCH: {email: ALLOWED_ON, sms: ALLOWED_OFF, inApp: ALLOWED_ON}"));
    refused(
        yaml(
            NotificationType.NEW_MATCH,
            "NEW_MATCH: {email: ALLOWED_ON, sms: NOT_ALLOWED, inApp: ALLOWED_ON,"
                + " defaultEmailFrequency: WEEKLY}"));
    refused("");
  }

  @Test
  void smsIsAllowedForEssentialTypes() {
    ChannelPolicy policy =
        load(
            yaml(
                NotificationType.ACCOUNT_LOCKED_ALERT,
                "ACCOUNT_LOCKED_ALERT: {email: ALLOWED_ON, sms: ALLOWED_ON, inApp: ALLOWED_ON,"
                    + " essential: true, mandatory: true, defaultEmailFrequency: IMMEDIATE}"));
    assertThat(policy.row(NotificationType.ACCOUNT_LOCKED_ALERT).essential()).isTrue();
    assertThat(policy.row(NotificationType.ACCOUNT_LOCKED_ALERT).mandatory()).isTrue();
  }
}
