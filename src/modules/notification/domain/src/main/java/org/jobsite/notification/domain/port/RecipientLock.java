package org.jobsite.notification.domain.port;

import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Transaction-scoped lock per recipient: serialises every read-modify-write of one user's rows
 * (dispatch, preferences, deletion). Taken first in every handler that touches one user.
 */
public interface RecipientLock {

  void lock(UserAccountId recipient);
}
