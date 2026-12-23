package org.jobsite.notification.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateId;
import org.jobsite.notification.domain.model.TemplateKey;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

  private static NotificationTemplate template(Channel channel, String subject, String body) {
    return NotificationTemplate.create(
            new TemplateId(UUID.randomUUID()),
            new TemplateKey("new-match"),
            channel,
            Language.EN,
            subject,
            body,
            Set.of("a", "b"),
            new UserAccountId(UUID.randomUUID()),
            Instant.EPOCH)
        .value();
  }

  private final TemplateRenderer renderer = new TemplateRenderer();

  @Test
  void emailValuesAreEscapedOnceAndSubjectIsNot() {
    var out =
        renderer.render(
            template(Channel.EMAIL, "S {{a}}", "B {{a}} {{b}}"), Map.of("a", "<x&\"'>", "b", "ok"));
    assertThat(out.value().subject()).isEqualTo("S <x&\"'>");
    assertThat(out.value().body()).isEqualTo("B &lt;x&amp;&quot;&#39;&gt; ok");
  }

  @Test
  void smsAndInAppAreNotEscaped() {
    assertThat(
            renderer
                .render(template(Channel.SMS, null, "B {{a}}"), Map.of("a", "<x>"))
                .value()
                .body())
        .isEqualTo("B <x>");
    var inApp =
        renderer.render(template(Channel.IN_APP, "S", "B {{a}}"), Map.of("a", "<x>")).value();
    assertThat(inApp.body()).isEqualTo("B <x>");
    assertThat(inApp.subject()).isEqualTo("S");
    assertThat(renderer.render(template(Channel.SMS, null, "B"), Map.of()).value().subject())
        .isNull();
  }

  @Test
  void strictFailsOnMissingParamsLenientBlanks() {
    var t = template(Channel.EMAIL, "S {{a}}", "B {{b}}");
    assertThat(renderer.render(t, Map.of("a", "1")).isFailure()).isTrue();
    assertThat(renderer.render(t, Map.of("b", "1")).isFailure()).isTrue();
    var lenient = renderer.renderLenient(t, Map.of());
    assertThat(lenient.subject()).isEqualTo("S ");
    assertThat(lenient.body()).isEqualTo("B ");
  }

  @Test
  void dollarAndBackslashInValuesAreLiteral() {
    var out = renderer.render(template(Channel.SMS, null, "B {{a}}"), Map.of("a", "$1\\x")).value();
    assertThat(out.body()).isEqualTo("B $1\\x");
  }
}
