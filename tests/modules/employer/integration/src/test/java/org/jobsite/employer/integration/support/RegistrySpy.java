package org.jobsite.employer.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.port.GovernmentRegistry;
import org.jobsite.employer.infrastructure.adapter.StubGovernmentRegistry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The {@code @Primary} {@link GovernmentRegistry} of the integration tests: delegates to the
 * production {@link StubGovernmentRegistry} (TD D9) and, on every mobile check (always made, the
 * mobile is mandatory), proves from a separate connection that the worker holds no transaction
 * (T-SAGA-EmployerVerification-02 at level I, Q-BC05-P10): no Spring transaction on the calling
 * thread, the request row is not locked ({@code FOR UPDATE NOWAIT}) and its claim is already
 * committed ({@code claimed_until} visible, Q-BC05-P03). A test can hold the call for one company.
 */
public final class RegistrySpy implements GovernmentRegistry {

  private final GovernmentRegistry delegate = new StubGovernmentRegistry();
  private final JdbcClient jdbc;
  private final Map<String, List<String>> violations = new ConcurrentHashMap<>();
  private final Map<String, Integer> mobileCalls = new ConcurrentHashMap<>();
  private final Map<String, CountDownLatch> entered = new ConcurrentHashMap<>();
  private final Map<String, CountDownLatch> release = new ConcurrentHashMap<>();

  public RegistrySpy(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public CheckOutcome checkRegistrationNumber(RegistrationNumber n) {
    return delegate.checkRegistrationNumber(n);
  }

  @Override
  public CheckOutcome checkVatNumber(VatNumber n) {
    return delegate.checkVatNumber(n);
  }

  @Override
  public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
    String company = companyId.value();
    mobileCalls.merge(company, 1, Integer::sum);
    List<String> found = new ArrayList<>();
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      found.add("a transaction is active on the calling thread");
    }
    try {
      List<Map<String, Object>> rows =
          jdbc.sql(
                  "SELECT vr.claimed_until FROM employer.verification_request vr"
                      + " JOIN employer.employer e ON e.id = vr.employer_id"
                      + " WHERE e.company_id = :c AND vr.state = 'AUTO_CHECK_PENDING'"
                      + " FOR UPDATE OF vr NOWAIT")
              .param("c", company)
              .query()
              .listOfRows();
      if (rows.isEmpty()) {
        found.add("no AUTO_CHECK_PENDING request visible to another connection");
      } else if (rows.get(0).get("claimed_until") == null) {
        found.add("claim not committed before the registry call");
      }
    } catch (RuntimeException e) {
      found.add("request row locked during the registry call: " + e.getMessage());
    }
    if (!found.isEmpty()) {
      violations.put(company, found);
    }
    CountDownLatch in = entered.get(company);
    CountDownLatch out = release.get(company);
    if (in != null && out != null) {
      in.countDown();
      try {
        out.await(30, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    return delegate.checkMobile(companyId, m);
  }

  /** Holds the next mobile check of {@code companyId} until {@link #release(String)}. */
  public CountDownLatch hold(String companyId) {
    CountDownLatch in = new CountDownLatch(1);
    entered.put(companyId, in);
    release.put(companyId, new CountDownLatch(1));
    return in;
  }

  public void release(String companyId) {
    CountDownLatch out = release.remove(companyId);
    entered.remove(companyId);
    if (out != null) {
      out.countDown();
    }
  }

  public int mobileCalls(String companyId) {
    return mobileCalls.getOrDefault(companyId, 0);
  }

  public List<String> violations(String companyId) {
    return violations.getOrDefault(companyId, List.of());
  }
}
