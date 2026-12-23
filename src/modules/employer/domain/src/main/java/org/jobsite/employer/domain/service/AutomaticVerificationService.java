package org.jobsite.employer.domain.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.port.GovernmentRegistry;

/**
 * Runs the three registry checks (package §7, Q-BC05-P10b): one call per check, in parallel on the
 * injected registry executor; a missing input gives {@code UNAVAILABLE} without a call; an
 * exception or a check slower than the timeout gives {@code UNAVAILABLE}. The caller must not hold
 * a transaction (SAGA-EV-2).
 */
public final class AutomaticVerificationService {

  private final GovernmentRegistry registry;
  private final Executor executor;
  private final Duration timeout;
  private final Clock clock;

  public AutomaticVerificationService(
      GovernmentRegistry registry, Executor executor, Duration timeout, Clock clock) {
    this.registry = Objects.requireNonNull(registry, "registry");
    this.executor = Objects.requireNonNull(executor, "executor");
    this.timeout = Objects.requireNonNull(timeout, "timeout");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public RegistryCheckResult check(CompanyIdentity identity, MobileNumber mobile) {
    CompletableFuture<CheckOutcome> reg =
        identity.registrationNumber() == null
            ? unavailable()
            : async(() -> registry.checkRegistrationNumber(identity.registrationNumber()));
    CompletableFuture<CheckOutcome> vat =
        identity.vatNumber() == null
            ? unavailable()
            : async(() -> registry.checkVatNumber(identity.vatNumber()));
    CompletableFuture<CheckOutcome> mob =
        async(() -> registry.checkMobile(identity.companyId(), mobile));
    return new RegistryCheckResult(reg.join(), vat.join(), mob.join(), clock.instant());
  }

  private static CompletableFuture<CheckOutcome> unavailable() {
    return CompletableFuture.completedFuture(CheckOutcome.UNAVAILABLE);
  }

  /**
   * Runs {@code call} on the registry executor, bounded by the timeout. A call that is rejected by
   * a saturated executor is {@code UNAVAILABLE} without running on the caller's thread; on timeout
   * the call is cancelled (interrupted) so the pool thread is freed (Q-BC05-P10b).
   */
  private CompletableFuture<CheckOutcome> async(Supplier<CheckOutcome> call) {
    CompletableFuture<CheckOutcome> outcome = new CompletableFuture<>();
    FutureTask<Void> task =
        new FutureTask<>(
            () -> {
              try {
                outcome.complete(call.get());
              } catch (RuntimeException e) {
                outcome.complete(CheckOutcome.UNAVAILABLE);
              }
            },
            null);
    try {
      executor.execute(task);
    } catch (RejectedExecutionException e) {
      return unavailable();
    }
    return outcome
        .completeOnTimeout(CheckOutcome.UNAVAILABLE, timeout.toMillis(), TimeUnit.MILLISECONDS)
        .whenComplete((v, e) -> task.cancel(true));
  }
}
