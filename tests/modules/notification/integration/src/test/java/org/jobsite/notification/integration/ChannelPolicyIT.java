package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.integration.support.NotificationTestApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;

/**
 * T-BC15-I09 (P) AC-BC15-02 AC-BC15-15: the context starts with the production {@code
 * notification/channel-policy.yml}, and does not start with a copy that allows SMS for NEW_MATCH.
 * Each context is built by hand (not the cached test context) and closed again.
 */
@Tag("BC-15")
class ChannelPolicyIT {

  private static final String[] PROPERTIES = {
    "spring.flyway.enabled=false",
    "spring.jpa.open-in-view=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.profiles.active=it",
    "server.port=0",
    "jobsite.security.mode=stub",
    "jobsite.messaging.relay-poll-interval=50ms",
    "jobsite.messaging.inbox-poll-interval=50ms",
    "jobsite.notification.delivery.enabled=false",
    "jobsite.notification.digest.enabled=false",
    "jobsite.notification.sweeper.enabled=false",
    "jobsite.notification.unsubscribe.hmac-secret=it-secret-0123456789abcdef0123456789abcdef"
  };

  @TempDir Path dir;

  private ConfigurableApplicationContext start(String policyLocation) {
    return new SpringApplicationBuilder(NotificationTestApplication.class)
        .web(WebApplicationType.SERVLET)
        .properties(PROPERTIES)
        .properties("jobsite.notification.channel-policy=" + policyLocation)
        .run();
  }

  private String production() throws Exception {
    try (var in = new ClassPathResource("notification/channel-policy.yml").getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName(
      "T-BC15-I09 AC-BC15-02 the application context starts with the production channel-policy.yml named explicitly as classpath:notification/channel-policy.yml, and its policy has the SMS row of ACCOUNT_LOCKED_ALERT and none for NEW_MATCH")
  void productionPolicyStarts() {
    try (ConfigurableApplicationContext context =
        start("classpath:notification/channel-policy.yml")) {
      ChannelPolicy policy = context.getBean(ChannelPolicy.class);

      assertThat(policy.row(NotificationType.NEW_MATCH).sms()).isEqualTo(ChannelMode.NOT_ALLOWED);
      assertThat(policy.row(NotificationType.ACCOUNT_LOCKED_ALERT).sms())
          .isEqualTo(ChannelMode.ALLOWED_ON);
    }
  }

  @Test
  @DisplayName(
      "T-BC15-I09 AC-BC15-02 AC-BC15-15 a file: copy of the policy whose NEW_MATCH row allows SMS (a non-essential type) stops the startup with NOTIFICATION_CHANNEL_POLICY_INVALID")
  void tamperedSmsPolicyFailsStartup() throws Exception {
    String yaml = production();
    Matcher m =
        Pattern.compile("(?m)(^\\s*NEW_MATCH:[\\s\\S]*?\\bsms:\\s*)NOT_ALLOWED").matcher(yaml);
    assertThat(m.find()).as("NEW_MATCH row with sms: NOT_ALLOWED in the production file").isTrue();
    String tampered = m.replaceFirst("$1ALLOWED_ON");
    assertThat(tampered).isNotEqualTo(yaml);
    Path file = dir.resolve("channel-policy.yml");
    Files.writeString(file, tampered, StandardCharsets.UTF_8);

    assertThatThrownBy(() -> start("file:" + file.toAbsolutePath()).close())
        .hasStackTraceContaining("NOTIFICATION_CHANNEL_POLICY_INVALID");
  }

  @Test
  @DisplayName(
      "T-BC15-I09 AC-BC15-02 a file: copy of the policy without the ACCOUNT_LOCKED_ALERT row (a catalog type) stops the startup with NOTIFICATION_CHANNEL_POLICY_INVALID")
  void incompletePolicyFailsStartup() throws Exception {
    String yaml = production();
    String[] lines = yaml.split("\n", -1);
    StringBuilder out = new StringBuilder();
    boolean removed = false;
    for (String line : lines) {
      if (line.contains("ACCOUNT_LOCKED_ALERT")) {
        removed = true;
        continue;
      }
      out.append(line).append('\n');
    }
    assertThat(removed).isTrue();
    Path file = dir.resolve("incomplete.yml");
    Files.writeString(file, out.toString(), StandardCharsets.UTF_8);

    assertThatThrownBy(() -> start("file:" + file.toAbsolutePath()).close())
        .hasStackTraceContaining("NOTIFICATION_CHANNEL_POLICY_INVALID");
  }
}
