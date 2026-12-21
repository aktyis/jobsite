package org.jobsite.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.content.api.dto.CacheEvictionRequest;
import org.jobsite.content.application.command.EvictContentCacheCommand;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Q-BC06-PL-08: the webhook secret check (fail closed, exact bytes). */
@Tag("BC-06")
class CacheEvictionControllerTest {

  private static final String SECRET = "it-webhook-secret-0123456789";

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

  @Test
  void rightSecretIsAccepted() {
    CacheEvictionController c = new CacheEvictionController(bus, SECRET);
    assertThat(c.authorized(SECRET)).isTrue();
    assertThat(
            c.evict(SECRET, new CacheEvictionRequest("news-article", "7")).getStatusCode().value())
        .isEqualTo(202);
    assertThat(sent).singleElement().isEqualTo(new EvictContentCacheCommand("news-article", "7"));
  }

  @Test
  void bodyIsOptional() {
    new CacheEvictionController(bus, SECRET).evict(SECRET, null);
    assertThat(sent).singleElement().isEqualTo(new EvictContentCacheCommand(null, null));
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
    CacheEvictionController c = new CacheEvictionController(bus, SECRET);
    assertThat(c.authorized(provided)).isFalse();
    assertThatThrownBy(() -> c.evict(provided, null))
        .isInstanceOfSatisfying(
            ResultFailureException.class,
            e -> assertThat(e.error().code()).isEqualTo("CONTENT_WEBHOOK_UNAUTHORIZED"));
    assertThat(sent).isEmpty();
  }

  @Test
  void blankConfiguredSecretFailsClosed() {
    for (String configured : new String[] {"", null}) {
      CacheEvictionController c = new CacheEvictionController(bus, configured);
      assertThat(c.authorized("")).isFalse();
      assertThat(c.authorized("anything")).isFalse();
    }
    assertThat(sent).isEmpty();
  }
}
