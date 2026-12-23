package org.jobsite.employer.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.model.EmployerSearchPage;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * Fake {@link EmployerRepository} (Foundations §10.3): a map by id that mirrors the database guards
 * of package §11 ({@code uq_employer_company_id}, {@code uq_employer_registration_number}, PK
 * {@code employer_membership.user_account_id}) as {@code Failure}s, like the flushing JPA
 * repository does (Q-BC05-P12). It stores references and is NOT rolled back by a failed send.
 *
 * <p>Fault injection: {@link #failNextAdd}/{@link #failNextSave} return the given failure once;
 * {@link #unreachable} makes every read and write of one employer throw (a lost database
 * connection), so no aggregate is loaded and mutated before the fault (T-BC05-A31).
 */
public final class InMemoryEmployerRepository implements EmployerRepository {

  private final Map<EmployerId, Employer> byId = new LinkedHashMap<>();
  private final Set<EmployerId> unreachable = new HashSet<>();
  private Error nextAddFailure;
  private Error nextSaveFailure;

  @Override
  public synchronized Optional<Employer> findById(EmployerId id) {
    guard(id);
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized Optional<Employer> findByMemberUserAccountId(UserAccountId userAccountId) {
    for (Employer e : byId.values()) {
      if (e.members().stream().anyMatch(m -> m.userAccountId().equals(userAccountId))) {
        guard(e.id());
        return Optional.of(e);
      }
    }
    return Optional.empty();
  }

  @Override
  public synchronized boolean existsByCompanyId(CompanyId companyId) {
    return byId.values().stream()
        .anyMatch(e -> e.companyIdentity().companyId().value().equals(companyId.value()));
  }

  @Override
  public synchronized boolean existsByRegistrationNumber(RegistrationNumber registrationNumber) {
    return byId.values().stream()
        .map(e -> e.companyIdentity().registrationNumber())
        .anyMatch(r -> r != null && r.value().equals(registrationNumber.value()));
  }

  @Override
  public synchronized Result<Void> add(Employer employer) {
    if (nextAddFailure != null) {
      Error e = nextAddFailure;
      nextAddFailure = null;
      return Result.failure(e);
    }
    if (existsByCompanyId(employer.companyIdentity().companyId())) {
      return Result.failure(Error.conflict(Codes.COMPANY_ID_TAKEN, "uq_employer_company_id"));
    }
    RegistrationNumber regNo = employer.companyIdentity().registrationNumber();
    if (regNo != null && existsByRegistrationNumber(regNo)) {
      return Result.failure(
          Error.conflict(Codes.REGISTRATION_NUMBER_TAKEN, "uq_employer_registration_number"));
    }
    Result<Void> members = membershipPk(employer);
    if (members.isFailure()) {
      return members;
    }
    byId.put(employer.id(), employer);
    return Result.success();
  }

  @Override
  public synchronized Result<Void> save(Employer employer) {
    guard(employer.id());
    if (nextSaveFailure != null) {
      Error e = nextSaveFailure;
      nextSaveFailure = null;
      return Result.failure(e);
    }
    Result<Void> members = membershipPk(employer);
    if (members.isFailure()) {
      return members;
    }
    byId.put(employer.id(), employer);
    return Result.success();
  }

  @Override
  public synchronized EmployerSearchPage search(EmployerStatus status, int page, int size) {
    List<Employer> matching = new ArrayList<>();
    for (Employer e : byId.values()) {
      if (status == null || e.status() == status) {
        matching.add(0, e); // newest insertion first on equal registeredAt
      }
    }
    matching.sort(Comparator.comparing(Employer::registeredAt).reversed());
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return new EmployerSearchPage(List.copyOf(matching.subList(from, to)), matching.size());
  }

  private Result<Void> membershipPk(Employer employer) {
    for (EmployerMembership m : employer.members()) {
      for (Employer other : byId.values()) {
        if (!other.id().equals(employer.id())
            && other.members().stream()
                .anyMatch(o -> o.userAccountId().equals(m.userAccountId()))) {
          return Result.failure(
              Error.conflict(Codes.USER_ALREADY_MEMBER, "employer_membership primary key"));
        }
      }
    }
    return Result.success();
  }

  private void guard(EmployerId id) {
    if (unreachable.contains(id)) {
      throw new IllegalStateException("simulated: employer store unreachable for " + id.value());
    }
  }

  public synchronized void failNextAdd(Error error) {
    this.nextAddFailure = Objects.requireNonNull(error);
  }

  public synchronized void failNextSave(Error error) {
    this.nextSaveFailure = Objects.requireNonNull(error);
  }

  public synchronized void unreachable(EmployerId id) {
    unreachable.add(id);
  }

  public synchronized void reachable(EmployerId id) {
    unreachable.remove(id);
  }

  /** Read-back without fault injection (Foundations §10.3). */
  public synchronized Employer get(EmployerId id) {
    Employer e = byId.get(id);
    if (e == null) {
      throw new AssertionError("no employer " + id);
    }
    return e;
  }

  public synchronized int count() {
    return byId.size();
  }
}
