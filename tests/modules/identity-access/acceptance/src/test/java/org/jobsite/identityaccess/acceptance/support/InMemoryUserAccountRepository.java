package org.jobsite.identityaccess.acceptance.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;

/**
 * Fake {@link UserAccountRepository} (Foundations §10.3): a map by id. Uniqueness of email/mobile
 * is NOT enforced here (the partial unique indexes are pinned by T-BC01-I02); the handler must
 * check.
 */
public final class InMemoryUserAccountRepository implements UserAccountRepository {

  private final Map<UserAccountId, UserAccount> byId = new LinkedHashMap<>();

  @Override
  public synchronized Optional<UserAccount> findById(UserAccountId id) {
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized Optional<UserAccount> findByEmail(EmailAddress email) {
    return byId.values().stream().filter(a -> email.equals(a.email())).findFirst();
  }

  @Override
  public synchronized Optional<UserAccount> findByMobile(MobileNumber mobile) {
    return byId.values().stream().filter(a -> mobile.equals(a.mobile())).findFirst();
  }

  @Override
  public synchronized boolean existsWithRole(Role role) {
    return byId.values().stream().anyMatch(a -> a.roles().contains(role));
  }

  @Override
  public synchronized List<UserAccount> findPurgeDue(Instant now, int limit) {
    return byId.values().stream()
        .filter(a -> a.status() == AccountStatus.PURGE_PENDING)
        .filter(a -> a.purgeDueAt() != null && !a.purgeDueAt().isAfter(now))
        .sorted(Comparator.comparing(UserAccount::purgeDueAt))
        .limit(limit)
        .toList();
  }

  @Override
  public synchronized void save(UserAccount account) {
    byId.put(account.id(), account);
  }

  @Override
  public synchronized void delete(UserAccountId id) {
    byId.remove(id);
  }

  /** Number of stored accounts (test inspection). */
  public synchronized int count() {
    return byId.size();
  }
}
