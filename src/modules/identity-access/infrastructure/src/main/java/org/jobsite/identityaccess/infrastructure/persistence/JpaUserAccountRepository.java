package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceException;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/**
 * JPA implementation of {@link UserAccountRepository}: {@code user_account} through JPA (writes
 * flushed at once), {@code role_assignment} through JDBC in the same transaction. A concurrent
 * insert of a taken email or mobile maps to {@code EMAIL_TAKEN} / {@code MOBILE_TAKEN}.
 */
public class JpaUserAccountRepository implements UserAccountRepository {

  static final String EMAIL_INDEX = "ux_user_account_email";
  static final String MOBILE_INDEX = "ux_user_account_mobile";

  private final EntityManager em;
  private final JdbcClient jdbc;
  private final Clock clock;

  public JpaUserAccountRepository(EntityManagerFactory emf, JdbcClient jdbc, Clock clock) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Optional<UserAccount> findById(UserAccountId id) {
    return Optional.ofNullable(em.find(UserAccountJpaEntity.class, id.value())).map(this::toDomain);
  }

  @Override
  public Optional<UserAccount> findByEmail(EmailAddress email) {
    return single("u.email = :v", email.value());
  }

  @Override
  public Optional<UserAccount> findByMobile(MobileNumber mobile) {
    return single("u.mobile = :v", mobile.value());
  }

  private Optional<UserAccount> single(String where, String value) {
    return em
        .createQuery(
            "select u from IdentityAccessUserAccount u where " + where, UserAccountJpaEntity.class)
        .setParameter("v", value)
        .getResultList()
        .stream()
        .findFirst()
        .map(this::toDomain);
  }

  @Override
  public boolean existsWithRole(Role role) {
    return Boolean.TRUE.equals(
        jdbc.sql(
                "SELECT EXISTS (SELECT 1 FROM identity_access.role_assignment r"
                    + " JOIN identity_access.user_account a ON a.user_account_id = r.user_account_id"
                    + " WHERE r.role = :role AND a.status <> 'PURGED')")
            .param("role", role.name())
            .query(Boolean.class)
            .single());
  }

  @Override
  public List<UserAccount> findPurgeDue(Instant now, int limit) {
    return em
        .createQuery(
            "select u from IdentityAccessUserAccount u where u.status = 'PURGE_PENDING'"
                + " and u.purgeDueAt <= :now order by u.purgeDueAt",
            UserAccountJpaEntity.class)
        .setParameter("now", now)
        .setMaxResults(limit)
        .getResultList()
        .stream()
        .map(this::toDomain)
        .toList();
  }

  @Override
  public Optional<UserAccount> claimById(UserAccountId id) {
    return locked(id, " FOR UPDATE SKIP LOCKED");
  }

  @Override
  public Optional<UserAccount> lockById(UserAccountId id) {
    return locked(id, " FOR UPDATE");
  }

  private Optional<UserAccount> locked(UserAccountId id, String lockClause) {
    @SuppressWarnings("unchecked")
    List<UserAccountJpaEntity> rows =
        em.createNativeQuery(
                "SELECT * FROM identity_access.user_account WHERE user_account_id = :id"
                    + lockClause,
                UserAccountJpaEntity.class)
            .setParameter("id", id.value())
            .getResultList();
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    UserAccountJpaEntity e = rows.get(0);
    em.refresh(e);
    return Optional.of(toDomain(e));
  }

  /**
   * Writes the account. When the role set changes, the account version is force-incremented, so two
   * concurrent role changes cannot both pass INV-BC01-12 (review S9); the loser gets {@link
   * ObjectOptimisticLockingFailureException} (409 {@code COMMON_CONCURRENT_MODIFICATION}).
   */
  @Override
  public void save(UserAccount account) {
    UserAccountJpaEntity e = em.find(UserAccountJpaEntity.class, account.id().value());
    try {
      if (e == null) {
        e = new UserAccountJpaEntity(account.id().value());
        copy(account, e);
        em.persist(e);
      } else {
        copy(account, e);
        if (!rolesOf(e.userAccountId).equals(account.roles())) {
          em.lock(e, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        }
      }
      em.flush();
    } catch (OptimisticLockException ex) {
      throw new ObjectOptimisticLockingFailureException(
          UserAccountJpaEntity.class, account.id(), ex);
    }
    syncRoles(account);
  }

  @Override
  public Result<Void> add(UserAccount account) {
    UserAccountJpaEntity e = new UserAccountJpaEntity(account.id().value());
    copy(account, e);
    try {
      em.persist(e);
      em.flush();
    } catch (PersistenceException ex) {
      Optional<Result<Void>> taken = takenOf(ex);
      if (taken.isPresent()) {
        return taken.get();
      }
      throw ex;
    }
    syncRoles(account);
    return Result.success();
  }

  /** {@code EMAIL_TAKEN} / {@code MOBILE_TAKEN} if the exception names one of the indexes. */
  static Optional<Result<Void>> takenOf(Throwable ex) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      String message = t.getMessage();
      if (message != null && message.contains(EMAIL_INDEX)) {
        return Optional.of(Result.failure(IdentityAccessErrors.emailTaken()));
      }
      if (message != null && message.contains(MOBILE_INDEX)) {
        return Optional.of(Result.failure(IdentityAccessErrors.mobileTaken()));
      }
    }
    return Optional.empty();
  }

  @Override
  public void delete(UserAccountId id) {
    UserAccountJpaEntity e = em.find(UserAccountJpaEntity.class, id.value());
    if (e != null) {
      em.remove(e);
      em.flush();
    }
  }

  private void syncRoles(UserAccount account) {
    UUID id = account.id().value();
    Set<String> stored =
        new HashSet<>(
            jdbc.sql("SELECT role FROM identity_access.role_assignment WHERE user_account_id = :id")
                .param("id", id)
                .query(String.class)
                .list());
    Set<String> wanted = new HashSet<>();
    account.roles().forEach(r -> wanted.add(r.name()));
    for (String role : wanted) {
      if (!stored.contains(role)) {
        jdbc.sql(
                "INSERT INTO identity_access.role_assignment (user_account_id, role, assigned_at)"
                    + " VALUES (:id, :role, :at)")
            .param("id", id)
            .param("role", role)
            .param("at", java.sql.Timestamp.from(clock.instant()))
            .update();
      }
    }
    for (String role : stored) {
      if (!wanted.contains(role)) {
        jdbc.sql(
                "DELETE FROM identity_access.role_assignment WHERE user_account_id = :id"
                    + " AND role = :role")
            .param("id", id)
            .param("role", role)
            .update();
      }
    }
  }

  private Set<Role> rolesOf(UUID id) {
    Set<Role> roles = EnumSet.noneOf(Role.class);
    jdbc.sql("SELECT role FROM identity_access.role_assignment WHERE user_account_id = :id")
        .param("id", id)
        .query(String.class)
        .list()
        .forEach(r -> roles.add(Role.valueOf(r)));
    return roles;
  }

  private static void copy(UserAccount a, UserAccountJpaEntity e) {
    e.accountType = a.accountType().name();
    e.email = a.email() == null ? null : a.email().value();
    e.mobile = a.mobile() == null ? null : a.mobile().value();
    e.preferredLanguage = a.preferredLanguage().name().toLowerCase(Locale.ROOT);
    e.status = a.status().name();
    e.emailVerified = a.emailVerified();
    e.mobileVerified = a.mobileVerified();
    e.mfaEnabled = a.mfaEnabled();
    e.failedLoginCount = a.failedLoginCount();
    e.lockedUntil = a.lockedUntil();
    e.purgeRequestedAt = a.purgeRequestedAt();
    e.purgeDueAt = a.purgeDueAt();
    e.purgeCausationEventId = a.purgeCausationEventId();
    e.purgeCorrelationId = a.purgeCorrelationId();
    e.createdAt = a.createdAt();
    e.activatedAt = a.activatedAt();
    e.purgedAt = a.purgedAt();
  }

  private UserAccount toDomain(UserAccountJpaEntity e) {
    return UserAccount.builder()
        .id(new UserAccountId(e.userAccountId))
        .version(e.version)
        .accountType(AccountType.valueOf(e.accountType))
        .email(e.email == null ? null : new EmailAddress(e.email))
        .mobile(e.mobile == null ? null : new MobileNumber(e.mobile))
        .preferredLanguage(Language.valueOf(e.preferredLanguage.trim().toUpperCase(Locale.ROOT)))
        .status(AccountStatus.valueOf(e.status))
        .emailVerified(e.emailVerified)
        .mobileVerified(e.mobileVerified)
        .mfaEnabled(e.mfaEnabled)
        .failedLoginCount(e.failedLoginCount)
        .lockedUntil(e.lockedUntil)
        .roles(rolesOf(e.userAccountId))
        .purgeRequestedAt(e.purgeRequestedAt)
        .purgeDueAt(e.purgeDueAt)
        .purgeCausationEventId(e.purgeCausationEventId)
        .purgeCorrelationId(e.purgeCorrelationId)
        .createdAt(e.createdAt)
        .activatedAt(e.activatedAt)
        .purgedAt(e.purgedAt)
        .build();
  }
}
