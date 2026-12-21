package org.jobsite.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.content.application.command.EvictContentCacheCommand;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Q-BC06-PL-08: the webhook secret check (fail closed, exact bytes, checked before parsing). */
@Tag("BC-06")
class CacheEvictionControllerTest {

  private static final String SECRET = "it-webhook-secret-0123456789";
  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<Command<?>> sent = new ArrayList<>();
  private final CommandBus bus =
      new CommandBus() {
        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> send(Command<R> command) {
          sent.add(command);
          return (Result<R>) Result.success();
        }

        @Override
        public <R> Result<R> send(Command<R> command, MessageContext context) {
          return send(command);
        }
      };

  private CacheEvictionController controller(String secret) {
    return new CacheEvictionController(bus, JSON, secret);
  }

  private static String code(Throwable e) {
    return ((ResultFailureException) e).error().code();
  }

  @Test
  void rightSecretIsAcceptedAndTheBodyRead() {
    CacheEvictionController c = controller(SECRET);
    assertThat(c.authorized(SECRET)).isTrue();
    assertThat(
            c.evict(SECRET, "{\"model\":\"news-article\",\"ref\":\"7\"}").getStatusCode().value())
        .isEqualTo(202);
    assertThat(sent).singleElement().isEqualTo(new EvictContentCacheCommand("news-article", "7"));
  }

  @Test
  void bodyIsOptionalAndNonTextFieldsAreIgnored() {
    controller(SECRET).evict(SECRET, null);
    controller(SECRET).evict(SECRET, "  ");
    controller(SECRET).evict(SECRET, "{\"model\":{\"x\":1},\"ref\":null}");
    assertThat(sent)
        .containsExactly(
            new EvictContentCacheCommand(null, null),
            new EvictContentCacheCommand(null, null),
            new EvictContentCacheCommand(null, null));
  }

  @Test
  void configuredSecretIsStripped() {
    assertThat(controller("  " + SECRET + "\n").authorized(SECRET)).isTrue();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "wrong",
        "it-webhook-secret-012345678X",
        "it-webhook-secret-0123456789-suffix",
        "it-webhook",
        "IT-WEBHOOK-SECRET-0123456789",
        " it-webhook-secret-0123456789"
      })
  void missingOrWrongSecretIsUnauthorizedAndNothingIsSent(String provided) {
    CacheEvictionController c = controller(SECRET);
    assertThat(c.authorized(provided)).isFalse();
    assertThatThrownBy(() -> c.evict(provided, "{not json"))
        .satisfies(e -> assertThat(code(e)).isEqualTo("CONTENT_WEBHOOK_UNAUTHORIZED"));
    assertThat(sent).isEmpty();
  }

  @Test
  void malformedBodyAfterAuthorizationIsInvalid() {
    assertThatThrownBy(() -> controller(SECRET).evict(SECRET, "{not json"))
        .satisfies(e -> assertThat(code(e)).isEqualTo("CONTENT_INVALID_QUERY"));
    assertThatThrownBy(() -> controller(SECRET).evict(SECRET, "x".repeat(4097)))
        .satisfies(e -> assertThat(code(e)).isEqualTo("CONTENT_INVALID_QUERY"));
    assertThat(sent).isEmpty();
  }

  @Test
  void blankConfiguredSecretFailsClosed() {
    for (String configured : new String[] {"", "   ", null}) {
      CacheEvictionController c = controller(configured);
      assertThat(c.authorized("")).isFalse();
      assertThat(c.authorized("   ")).isFalse();
      assertThat(c.authorized("anything")).isFalse();
    }
    assertThat(sent).isEmpty();
  }

  @Test
  void configuredSecretShorterThan16BytesFailsStartup() {
    assertThatThrownBy(() -> controller("short-secret")).isInstanceOf(IllegalStateException.class);
    assertThat(controller("x".repeat(16)).authorized("x".repeat(16))).isTrue();
  }
}
