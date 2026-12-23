package org.jobsite.notification.integration.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.ContactLookup;

/**
 * Fake of the BC-01 {@link ContactLookup} contract. The state is static (thread-safe) because the
 * Spring context is cached across test classes; {@link #reset()} runs before every test.
 */
public final class FakeUpstreamContactLookup implements ContactLookup {

  private static final Map<UserAccountId, ContactDetails> CONTACTS = new ConcurrentHashMap<>();
  private static final AtomicBoolean DOWN = new AtomicBoolean();

  public static void reset() {
    CONTACTS.clear();
    DOWN.set(false);
  }

  public void put(
      UserAccountId id,
      String email,
      boolean emailVerified,
      String mobile,
      boolean mobileVerified,
      Language language) {
    CONTACTS.put(
        id, new ContactDetails(id, email, emailVerified, mobile, mobileVerified, language));
  }

  /** IAM erased the contact: the lookup answers empty. */
  public void erase(UserAccountId id) {
    CONTACTS.remove(id);
  }

  /** While true the lookup throws, as the BC-01 facade does when its query fails. */
  public void outage(boolean value) {
    DOWN.set(value);
  }

  @Override
  public Optional<ContactDetails> findContact(UserAccountId userAccountId) {
    if (DOWN.get()) {
      throw new IllegalStateException("BC-01 is down (test)");
    }
    return Optional.ofNullable(CONTACTS.get(userAccountId));
  }
}
