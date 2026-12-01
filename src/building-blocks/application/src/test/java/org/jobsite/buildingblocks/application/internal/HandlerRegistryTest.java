package org.jobsite.buildingblocks.application.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Startup validation and subscription tables of {@link HandlerRegistry} (K-40, §5.7). */
class HandlerRegistryTest {

  private static final ModuleId A = new ModuleId("module-a");
  private static final ModuleId B = new ModuleId("module-b");

  @IntegrationEventType(name = "Pinged", aggregateType = "Ping")
  record Pinged(String id) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return id;
    }
  }

  record Unannotated(String id) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return id;
    }
  }

  private static <E extends IntegrationEvent> IntegrationEventHandler<E> handler(
      Class<E> type, String name) {
    return new IntegrationEventHandler<>() {
      @Override
      public Class<E> eventType() {
        return type;
      }

      @Override
      public String name() {
        return name;
      }

      @Override
      public Result<Void> handle(EventEnvelope<E> envelope) {
        return Result.success();
      }
    };
  }

  private static HandlerSet events(ModuleId module, IntegrationEventHandler<?>... handlers) {
    return new HandlerSet(module, null, null, List.of(handlers));
  }

  @Test
  @DisplayName("subscriptions are listed per event type in registration order")
  void subscriptions() {
    HandlerRegistry registry =
        HandlerRegistry.of(
            events(A, handler(Pinged.class, "module-a.OnPinged")),
            events(B, handler(Pinged.class, "module-b.OnPinged")));

    assertThat(registry.subscriptions("Pinged"))
        .extracting(HandlerRegistry.EventRoute::module)
        .containsExactly(A, B);
    assertThat(registry.subscriptions("Unknown")).isEmpty();
    assertThat(registry.allSubscriptions()).hasSize(2);
    assertThat(registry.eventHandler(A, "module-a.OnPinged")).isPresent();
    assertThat(registry.eventHandler(B, "module-a.OnPinged")).isEmpty();
    assertThat(registry.eventHandler(A, "module-a.Missing")).isEmpty();
  }

  @Test
  @DisplayName("an event-handler name must be '<folder>.<HandlerClass>' of its module")
  void handlerNamePrefix() {
    assertThatThrownBy(() -> HandlerRegistry.of(events(A, handler(Pinged.class, "OnPinged"))))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> HandlerRegistry.of(events(A, handler(Pinged.class, "module-a."))))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> HandlerRegistry.of(events(A, handler(Pinged.class, "module-b.OnPinged"))))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> HandlerRegistry.of(events(A, handler(Pinged.class, null))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("two event handlers with the same name fail")
  void duplicateHandlerName() {
    assertThatThrownBy(() ->
            HandlerRegistry.of(
                events(
                    A,
                    handler(Pinged.class, "module-a.OnPinged"),
                    handler(Pinged.class, "module-a.OnPinged"))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("an event handler without event type or annotation fails")
  void eventTypeRequired() {
    assertThatThrownBy(() -> HandlerRegistry.of(events(A, handler(null, "module-a.OnNothing"))))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> HandlerRegistry.of(events(A, handler(Unannotated.class, "module-a.OnIt"))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @org.jobsite.buildingblocks.contracts.IntegrationEventType(
      name = "Pinged",
      aggregateType = "Ping")
  record OtherPinged(String id) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return id;
    }
  }

  @Test
  @DisplayName("two classes claiming one event-type name fail; lookup by name works")
  void eventTypeClaimedTwice() {
    assertThatThrownBy(() ->
            HandlerRegistry.of(
                events(A, handler(Pinged.class, "module-a.OnPinged")),
                events(B, handler(OtherPinged.class, "module-b.OnPinged"))))
        .isInstanceOf(IllegalStateException.class);
    HandlerRegistry registry = HandlerRegistry.of(events(A, handler(Pinged.class, "module-a.On")));
    assertThat(registry.eventRoute("module-a.On")).isPresent();
    assertThat(registry.eventRoute("module-a.Off")).isEmpty();
  }

  record Cmd() implements Command<Void> {}

  @Test
  @DisplayName("a command handler that declares no command type fails")
  void commandTypeRequired() {
    CommandHandler<Cmd, Void> noType =
        new CommandHandler<>() {
          @Override
          public Class<Cmd> commandType() {
            return null;
          }

          @Override
          public Result<Void> handle(Cmd command) {
            return Result.success();
          }
        };
    assertThatThrownBy(
            () -> HandlerRegistry.of(new HandlerSet(A, List.of(noType), List.of(), List.of())))
        .isInstanceOf(IllegalStateException.class);
  }
}
