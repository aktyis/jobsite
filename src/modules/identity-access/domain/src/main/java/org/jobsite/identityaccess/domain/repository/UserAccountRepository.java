package org.jobsite.identityaccess.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** Accounts with their roles (tables {@code user_account}, {@code role_assignment}). */
public interface UserAccountRepository {

  Optional<UserAccount> findById(UserAccountId id);

  Optional<UserAccount> findByEmail(EmailAddress email);

  Optional<UserAccount> findByMobile(MobileNumber mobile);

  boolean existsWithRole(Role role);

  /**
   * PURGE_PENDING accounts with {@code purgeDueAt <= now}, oldest first, at most {@code limit} (the
   * scheduler claims each one in its own transaction).
   */
  List<UserAccount> findPurgeDue(Instant now, int limit);

  /**
   * The account by id, locked for this transaction and skipped if another transaction holds it
   * ({@code FOR UPDATE SKIP LOCKED}, T-BC01-I13); the default simply reads it.
   */
  default Optional<UserAccount> claimById(UserAccountId id) {
    return findById(id);
  }

  /**
   * The account by id, locked for the rest of this transaction ({@code FOR UPDATE}, waiting for a
   * concurrent holder): failure counting serialises on it (P3-BC01-CR-B2). The default reads it.
   * Production adapters must override it (arch N-9): the default is not atomic and exists only for
   * single-threaded test doubles.
   */
  default Optional<UserAccount> lockById(UserAccountId id) {
    return findById(id);
  }

  void save(UserAccount account);

  /**
   * Inserts a new account; a concurrent insert of the same email or mobile (the unique indexes)
   * gives {@code EMAIL_TAKEN} / {@code MOBILE_TAKEN} instead of an exception (INV-BC01-01). The
   * default simply saves.
   */
  default Result<Void> add(UserAccount account) {
    save(account);
    return Result.success();
  }

  void delete(UserAccountId id);
}
