package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Test data for the BC-05 domain unit tests. */
public final class Employers {

  public static final Instant T0 = Instant.parse("2026-12-08T09:00:00Z");

  private Employers() {}

  public static UserAccountId user() {
    return new UserAccountId(UUID.randomUUID());
  }

  public static Actor actor(UserAccountId id, Role... roles) {
    return Actor.user(id, Set.of(roles), false);
  }

  public static CompanyIdentity identity(String companyId) {
    return new CompanyIdentity(
        CompanyId.of(companyId).value(),
        RegistrationNumber.of("R" + companyId).value(),
        VatNumber.of("V" + companyId).value());
  }

  /** A registered employer (PENDING_ACTIVATION) with {@code owner} as its first OWNER. */
  public static Employer registered(UserAccountId owner) {
    return Employer.register(
        new EmployerId(UUID.randomUUID()),
        "Acme",
        new ContactInfo(
            EmailAddress.of("o@acme.test").value(), MobileNumber.of("+970599000001").value()),
        identity("C-" + UUID.randomUUID().toString().substring(0, 6)),
        Language.EN,
        owner,
        T0);
  }

  /** An ACTIVE employer (verification PENDING). */
  public static Employer active(UserAccountId owner) {
    Employer e = registered(owner);
    e.activate(T0);
    e.pullDomainEvents();
    return e;
  }
}
