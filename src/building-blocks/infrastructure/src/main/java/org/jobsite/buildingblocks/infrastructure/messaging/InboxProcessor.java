package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.InboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stage 2 of delivery (Foundations §6.3 items 3–7): polls each module's inbox and handles every
 * ready row in one transaction of the subscriber: sets the message context (correlation and
 * causation from the envelope, actor SYSTEM; K-44, K-66), calls the handler and, on success, marks
 * the row PROCESSED in the same transaction.
 *
 * <p>On a {@code Failure} or an exception the handler's writes and outbox rows are rolled back;
 * then, in a new transaction: kind UNAVAILABLE or an exception → FAILED with backoff (DEAD after
 * {@code max-attempts}); any other kind → REJECTED with the code in {@code last_error} (K-62 …
 * K-65).
 *
 * <p>Each row is claimed with {@code FOR UPDATE SKIP LOCKED} inside its handling transaction and
 * every status change is guarded by the row's open status, so several threads or application
 * instances may poll the same inbox (review S2). Errors thrown by a handler (other than fatal
 * {@link VirtualMachineError}s) count as failed attempts, so a poison row ends DEAD (review S1).
 */
public final class InboxProcessor implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(InboxProcessor.class);

  private final JdbcInboxStore store;
  private final HandlerRegistryProvider handlers;
  private final ExecutionScope scope;
  private final Clock clock;
  private final TransactionTemplate handling;
  private final TransactionTemplate marking;
  private final int maxAttempts;
  private final int batchSize;
  private final ModulePollers pollers;
  private final MessagingSignals signals;

  /** Creates the processor over the given modules (started with the application context). */
  public InboxProcessor(
      List<ModuleId> modules,
      JdbcInboxStore store,
      HandlerRegistryProvider handlers,
      ExecutionScope scope,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals,
      RoundLimiter limiter) {
    this.store = Objects.requireNonNull(store, "store");
    this.handlers = Objects.requireNonNull(handlers, "handlers");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.signals = Objects.requireNonNull(signals, "signals");
    this.handling = new TransactionTemplate(transactions);
    this.handling.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.marking = new TransactionTemplate(transactions);
    this.marking.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.maxAttempts = properties.maxAttempts();
    this.batchSize = properties.batchSize();
    this.pollers =
        new ModulePollers(
            "inbox", modules, properties.inboxPollInterval(), limiter, this::processRound);
  }

  /** Wakes the module's inbox thread (e.g. after a replay). */
  public void wake(ModuleId module) {
    pollers.wake(module);
  }

  /** One round for a module; {@code true} if rows were handled. */
  boolean processRound(ModuleId module) {
    List<InboxRecord> ready = store.fetchReady(module, batchSize, clock.instant());
    ready.forEach(r -> process(module, r));
    return !ready.isEmpty();
  }

  private void process(ModuleId module, InboxRecord row) {
    Optional<IntegrationEventHandler<?>> handler =
        handlers.registry().eventHandler(module, row.handlerName());
    if (handler.isEmpty()) {
      log.error(
          "Inbox {}: no handler {} registered; parking event {} as DEAD",
          module,
          row.handlerName(),
          row.eventId());
      marking.executeWithoutResult(s ->
          store.markDead(
              module, row.eventId(), row.handlerName(), "no handler registered", clock.instant()));
      return;
    }
    Result<Void> outcome;
    try {
      outcome = handle(module, row, handler.get());
    } catch (VirtualMachineError e) {
      if (!(e instanceof StackOverflowError)) {
        throw e;
      }
      retryOrDead(module, row, Rows.describe(e));
      return;
    } catch (Exception | LinkageError | AssertionError e) { // review S1: poison rows end DEAD
      log.warn(
          "Inbox {}: handler {} threw on event {} (attempt {})",
          module,
          row.handlerName(),
          row.eventId(),
          row.attempts() + 1,
          e);
      retryOrDead(module, row, Rows.describe(e));
      return;
    }
    if (outcome == null || outcome.isSuccess()) {
      return; // null: another thread or instance holds the row (not claimed)
    }
    Error error = outcome.error();
    if (error.kind() == ErrorKind.UNAVAILABLE) {
      retryOrDead(module, row, error.code() + ": " + error.message());
    } else {
      marking.executeWithoutResult(s ->
          store.markRejected(module, row.eventId(), row.handlerName(), error, clock.instant()));
    }
  }

  /** Handles the row in one transaction; {@code null} if the row could not be claimed. */
  private Result<Void> handle(
      ModuleId module, InboxRecord row, IntegrationEventHandler<?> handler) {
    EventEnvelope<?> envelope = row.envelope();
    MessageContext context =
        new MessageContext(envelope.correlationId(), envelope.eventId(), Actor.system());
    ExecutionScope.Frame frame =
        new ExecutionScope.Frame(module, ExecutionScope.Kind.EVENT, context);
    return handling.execute(status -> {
      if (!store.claim(module, row.eventId(), row.handlerName())) {
        return null; // another thread or instance holds the row (review S2)
      }
      return scope.call(
          frame,
          () -> {
            Result<Void> result =
                Objects.requireNonNull(
                    invoke(handler, envelope), () -> handler.name() + " returned null");
            if (result.isSuccess()) {
              store.markProcessed(module, row.eventId(), row.handlerName(), clock.instant());
            } else {
              status.setRollbackOnly();
            }
            return result;
          });
    });
  }

  private void retryOrDead(ModuleId module, InboxRecord row, String error) {
    int attempt = row.attempts() + 1;
    marking.executeWithoutResult(s -> {
      if (attempt >= maxAttempts) {
        log.error(
            "Inbox {}: handler {} failed {} times on event {}; parked as DEAD",
            module,
            row.handlerName(),
            attempt,
            row.eventId());
        store.markDead(module, row.eventId(), row.handlerName(), error, clock.instant());
      } else {
        store.markFailed(
            module,
            row.eventId(),
            row.handlerName(),
            error,
            clock.instant().plus(Backoff.after(attempt)));
      }
    });
  }

  @SuppressWarnings("unchecked") // the payload was deserialized with the handler's eventType()
  private static <E extends IntegrationEvent> Result<Void> invoke(
      IntegrationEventHandler<E> handler, EventEnvelope<?> envelope) {
    if (!handler.eventType().isInstance(envelope.payload())) {
      throw new IllegalStateException(
          handler.name()
              + " expects "
              + handler.eventType().getName()
              + " but the payload is "
              + envelope.payload().getClass().getName());
    }
    return handler.handle((EventEnvelope<E>) envelope);
  }

  @Override
  public void start() {
    signals.onInboxReceived(pollers::wake);
    pollers.start();
  }

  @Override
  public void stop() {
    pollers.stop();
  }

  @Override
  public boolean isRunning() {
    return pollers.isRunning();
  }

  @Override
  public int getPhase() {
    return OutboxRelay.PHASE;
  }
}
