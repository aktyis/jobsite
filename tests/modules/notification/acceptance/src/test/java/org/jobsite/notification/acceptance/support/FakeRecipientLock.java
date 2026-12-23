package org.jobsite.notification.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.port.RecipientLock;

/** Port fake: records the recipients locked; the lock itself is a no-op in memory. */
public final class FakeRecipientLock implements RecipientLock {

  private final List<UserAccountId> locked = new ArrayList<>();

  @Override
  public void lock(UserAccountId recipient) {
    locked.add(recipient);
  }

  public long lockCount(UserAccountId recipient) {
    return locked.stream().filter(recipient::equals).count();
  }
}
