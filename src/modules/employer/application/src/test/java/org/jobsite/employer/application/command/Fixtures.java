package org.jobsite.employer.application.command;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.ContactInfo;
import org.jobsite.employer.domain.model.EmailAddress;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerSearchPage;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/** Minimal in-memory ports for the application unit tests. */
final class Fixtures {

  static final Instant T0 = Instant.parse("2026-12-08T09:00:00Z");

  private Fixtures() {}

  static Employer activeEmployer(UserAccountId owner, String companyId) {
    Employer e =
        Employer.register(
            new EmployerId(UUID.randomUUID()),
            "Acme " + companyId,
            new ContactInfo(
                EmailAddress.of("o@acme.test").value(), MobileNumber.of("+970599000001").value()),
            new CompanyIdentity(
                CompanyId.of(companyId).value(),
                RegistrationNumber.of("R" + companyId).value(),
                VatNumber.of("V" + companyId).value()),
            Language.EN,
            owner,
            T0);
    e.activate(T0);
    e.pullDomainEvents();
    return e;
  }

  static final class Employers implements EmployerRepository {
    final Map<EmployerId, Employer> byId = new LinkedHashMap<>();
    int saves;
    RuntimeException throwOnSave;

    Employer put(Employer e) {
      byId.put(e.id(), e);
      return e;
    }

    @Override
    public Optional<Employer> findById(EmployerId id) {
      return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Employer> findByMemberUserAccountId(UserAccountId u) {
      return byId.values().stream().filter(e -> e.membershipOf(u).isPresent()).findFirst();
    }

    @Override
    public boolean existsByCompanyId(CompanyId companyId) {
      return byId.values().stream()
          .anyMatch(e -> e.companyIdentity().companyId().equals(companyId));
    }

    @Override
    public boolean existsByRegistrationNumber(RegistrationNumber n) {
      return false;
    }

    @Override
    public Result<Void> add(Employer employer) {
      byId.put(employer.id(), employer);
      return Result.success();
    }

    @Override
    public Result<Void> save(Employer employer) {
      if (throwOnSave != null) {
        throw throwOnSave;
      }
      saves++;
      byId.put(employer.id(), employer);
      return Result.success();
    }

    @Override
    public EmployerSearchPage search(EmployerStatus status, int page, int size) {
      return new EmployerSearchPage(List.copyOf(byId.values()), byId.size());
    }
  }

  static final class Requests implements VerificationRequestRepository {
    final Map<VerificationRequestId, VerificationRequest> byId = new LinkedHashMap<>();
    final List<Duration> leases = new ArrayList<>();

    @Override
    public Optional<VerificationRequest> findById(VerificationRequestId id) {
      return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<VerificationRequest> findOpenByEmployer(EmployerId employerId) {
      return byId.values().stream()
          .filter(r -> r.employerId().equals(employerId) && r.state().isOpen())
          .findFirst();
    }

    @Override
    public Optional<VerificationRequest> findLatestByEmployer(EmployerId employerId) {
      return byId.values().stream()
          .filter(r -> r.employerId().equals(employerId))
          .max(Comparator.comparing(VerificationRequest::openedAt));
    }

    @Override
    public Result<Void> add(VerificationRequest request) {
      byId.put(request.id(), request);
      return Result.success();
    }

    @Override
    public Result<Void> save(VerificationRequest request) {
      byId.put(request.id(), request);
      return Result.success();
    }

    @Override
    public List<VerificationRequest> claimAutoCheckBatch(int limit, Instant now, Duration lease) {
      leases.add(lease);
      return byId.values().stream()
          .filter(r -> r.state().name().equals("AUTO_CHECK_PENDING"))
          .limit(limit)
          .toList();
    }

    @Override
    public List<EmployerId> findMisalignedEmployerIds(int limit) {
      return List.of();
    }
  }

  static final class Iam implements IdentityProvisioning {
    final List<String> calls = new ArrayList<>();

    @Override
    public Result<UserAccountId> createEmployerOwnerAccount(
        String email, String mobileE164, char[] password, Language preferredLanguage) {
      calls.add("create");
      return Result.success(new UserAccountId(UUID.randomUUID()));
    }

    @Override
    public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
      calls.add("delete");
      return Result.success();
    }

    @Override
    public Result<Void> grantEmployerRole(UserAccountId target, MembershipRole role) {
      calls.add("grant:" + role);
      return Result.success();
    }

    @Override
    public Result<Void> revokeEmployerRole(UserAccountId target, MembershipRole role) {
      calls.add("revoke:" + role);
      return Result.success();
    }
  }
}
