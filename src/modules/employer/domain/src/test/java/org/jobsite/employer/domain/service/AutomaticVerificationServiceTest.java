package org.jobsite.employer.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.Employers;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.port.GovernmentRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The registry checks: on the given executor, bounded by the injectable timeout (Q-BC05-P10). */
class AutomaticVerificationServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final ExecutorService pool = Executors.newFixedThreadPool(3);
  private final MobileNumber mobile = MobileNumber.of("+970599000001").value();
  private final CountDownLatch release = new CountDownLatch(1);

  @AfterEach
  void stop() {
    release.countDown();
    pool.shutdownNow();
  }

  /** Answers {@code outcome}, optionally blocking until released; records the calling threads. */
  private class Registry implements GovernmentRegistry {
    final List<String> calls = new CopyOnWriteArrayList<>();
    final List<String> threads = new CopyOnWriteArrayList<>();
    final CheckOutcome outcome;
    final boolean hang;

    Registry(CheckOutcome outcome, boolean hang) {
      this.outcome = outcome;
      this.hang = hang;
    }

    private CheckOutcome answer(String call) {
      calls.add(call);
      threads.add(Thread.currentThread().getName());
      if (hang) {
        try {
          release.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }
      return outcome;
    }

    @Override
    public CheckOutcome checkRegistrationNumber(RegistrationNumber n) {
      return answer("reg");
    }

    @Override
    public CheckOutcome checkVatNumber(VatNumber n) {
      return answer("vat");
    }

    @Override
    public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
      return answer("mobile");
    }
  }

  @Test
  void allChecksRunOnTheExecutorAndCheckedAtComesFromTheClock() {
    Registry registry = new Registry(CheckOutcome.MATCH, false);
    AutomaticVerificationService service =
        new AutomaticVerificationService(registry, pool, Duration.ofSeconds(3), clock);

    RegistryCheckResult r = service.check(Employers.identity("C-100"), mobile);

    assertThat(r.allMatch()).isTrue();
    assertThat(r.checkedAt()).isEqualTo(NOW);
    assertThat(registry.calls).containsExactlyInAnyOrder("reg", "vat", "mobile");
    assertThat(registry.threads).doesNotContain(Thread.currentThread().getName());
  }

  @Test
  void aHangingRegistryIsUnavailableAfterTheInjectedTimeout() {
    Registry registry = new Registry(CheckOutcome.MATCH, true);
    AutomaticVerificationService service =
        new AutomaticVerificationService(registry, pool, Duration.ofMillis(100), clock);
    long start = System.nanoTime();

    RegistryCheckResult r = service.check(Employers.identity("C-200"), mobile);

    assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    assertThat(r.registrationNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.vatNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.mobile()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.failureReason()).isEqualTo("REGISTRY_UNAVAILABLE");
  }

  @Test
  void aThrowingRegistryIsUnavailable() {
    GovernmentRegistry failing =
        new Registry(CheckOutcome.MATCH, false) {
          @Override
          public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
            throw new IllegalStateException("down");
          }
        };
    AutomaticVerificationService service =
        new AutomaticVerificationService(failing, pool, Duration.ofSeconds(3), clock);

    RegistryCheckResult r = service.check(Employers.identity("C-300"), mobile);

    assertThat(r.mobile()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.registrationNumber()).isEqualTo(CheckOutcome.MATCH);
    assertThat(r.allMatch()).isFalse();
  }

  @Test
  void missingRegistrationAndVatAreUnavailableWithoutACall() {
    Registry registry = new Registry(CheckOutcome.MATCH, false);
    AutomaticVerificationService service =
        new AutomaticVerificationService(registry, pool, Duration.ofSeconds(3), clock);

    RegistryCheckResult r =
        service.check(new CompanyIdentity(CompanyId.of("C-400").value(), null, null), mobile);

    assertThat(registry.calls).containsExactly("mobile");
    assertThat(r.registrationNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.vatNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.mobile()).isEqualTo(CheckOutcome.MATCH);
  }

  @Test
  void aSaturatedExecutorGivesUnavailableWithoutRunningOnTheCaller() {
    Registry registry = new Registry(CheckOutcome.MATCH, false);
    java.util.concurrent.Executor rejecting =
        task -> {
          throw new java.util.concurrent.RejectedExecutionException("full");
        };
    AutomaticVerificationService service =
        new AutomaticVerificationService(registry, rejecting, Duration.ofSeconds(3), clock);

    RegistryCheckResult r = service.check(Employers.identity("C-500"), mobile);

    assertThat(registry.calls).isEmpty();
    assertThat(r.registrationNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.vatNumber()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(r.mobile()).isEqualTo(CheckOutcome.UNAVAILABLE);
  }

  @Test
  void aTimedOutCallIsInterruptedSoItsThreadIsFreed() throws Exception {
    CountDownLatch interrupted = new CountDownLatch(1);
    Registry registry =
        new Registry(CheckOutcome.MATCH, false) {
          @Override
          public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
            try {
              Thread.sleep(10_000);
            } catch (InterruptedException e) {
              interrupted.countDown();
            }
            return CheckOutcome.MATCH;
          }
        };
    AutomaticVerificationService service =
        new AutomaticVerificationService(registry, pool, Duration.ofMillis(100), clock);

    RegistryCheckResult r = service.check(Employers.identity("C-600"), mobile);

    assertThat(r.mobile()).isEqualTo(CheckOutcome.UNAVAILABLE);
    assertThat(interrupted.await(2, TimeUnit.SECONDS)).isTrue();
  }
}
