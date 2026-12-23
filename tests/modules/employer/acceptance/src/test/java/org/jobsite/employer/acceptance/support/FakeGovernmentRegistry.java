package org.jobsite.employer.acceptance.support;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.port.GovernmentRegistry;

/**
 * Double of the {@code GovernmentRegistry} port. By default every check answers {@code
 * UNAVAILABLE}, exactly like the Phase 1 {@code StubGovernmentRegistry} (TD D9; the real stub is
 * exercised at level I). Outcomes, a delay on the VAT check (T-BC05-A29) and a thrown exception are
 * programmable. Each call is checked with {@link NoUnitWatch} (T-SAGA-EmployerVerification-02) and
 * recorded as {@code reg:<n>}, {@code vat:<n>}, {@code mobile:<companyId>:<mobile>}.
 */
public final class FakeGovernmentRegistry implements GovernmentRegistry {

  private final NoUnitWatch watch;
  private final List<String> calls = new ArrayList<>();
  private CheckOutcome registrationNumber = CheckOutcome.UNAVAILABLE;
  private CheckOutcome vatNumber = CheckOutcome.UNAVAILABLE;
  private CheckOutcome mobile = CheckOutcome.UNAVAILABLE;
  private Duration vatDelay = Duration.ZERO;
  private RuntimeException failure;

  public FakeGovernmentRegistry(NoUnitWatch watch) {
    this.watch = watch;
  }

  /** Programs the three outcomes. */
  public synchronized FakeGovernmentRegistry answer(
      CheckOutcome registrationNumber, CheckOutcome vatNumber, CheckOutcome mobile) {
    this.registrationNumber = registrationNumber;
    this.vatNumber = vatNumber;
    this.mobile = mobile;
    return this;
  }

  public FakeGovernmentRegistry allMatch() {
    return answer(CheckOutcome.MATCH, CheckOutcome.MATCH, CheckOutcome.MATCH);
  }

  /** The VAT check blocks this long before answering (the scenario, not a test sleep). */
  public synchronized FakeGovernmentRegistry delayVat(Duration delay) {
    this.vatDelay = delay;
    return this;
  }

  public synchronized FakeGovernmentRegistry failWith(RuntimeException e) {
    this.failure = e;
    return this;
  }

  @Override
  public CheckOutcome checkRegistrationNumber(RegistrationNumber n) {
    watch.checkRegistryCall("checkRegistrationNumber");
    synchronized (this) {
      calls.add("reg:" + n.value());
      if (failure != null) {
        throw failure;
      }
      return registrationNumber;
    }
  }

  @Override
  public CheckOutcome checkVatNumber(VatNumber n) {
    watch.checkRegistryCall("checkVatNumber");
    Duration delay;
    CheckOutcome answer;
    synchronized (this) {
      calls.add("vat:" + n.value());
      if (failure != null) {
        throw failure;
      }
      delay = vatDelay;
      answer = vatNumber;
    }
    if (!delay.isZero()) {
      try {
        Thread.sleep(delay.toMillis());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("interrupted", e);
      }
    }
    return answer;
  }

  @Override
  public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
    watch.checkRegistryCall("checkMobile");
    synchronized (this) {
      calls.add("mobile:" + companyId.value() + ":" + m.value());
      if (failure != null) {
        throw failure;
      }
      return mobile;
    }
  }

  public synchronized List<String> calls() {
    return List.copyOf(calls);
  }

  /** Calls whose line starts with {@code prefix} ("reg", "vat", "mobile"). */
  public synchronized List<String> calls(String prefix) {
    return calls.stream().filter(c -> c.startsWith(prefix + ":")).toList();
  }
}
