package org.jobsite.notification.application;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotificationId;

/**
 * In-process fan-out of in-app changes to live streams. The store calls it after the transaction
 * committed; a listener must not block (it hands the work to its own executor) and must not throw.
 */
public final class InAppNotificationHub {

  /** A consumer of committed in-app changes. */
  public interface Listener {

    /** A new item was created for the user. */
    void created(UserAccountId user, InAppNotificationId id);

    /** An item of the user was read or deleted (the unread count may have changed). */
    void changed(UserAccountId user);
  }

  private static final System.Logger LOG = System.getLogger(InAppNotificationHub.class.getName());

  private final List<Listener> listeners = new CopyOnWriteArrayList<>();

  public void register(Listener listener) {
    listeners.add(Objects.requireNonNull(listener, "listener"));
  }

  public void unregister(Listener listener) {
    listeners.remove(listener);
  }

  public void publishCreated(UserAccountId user, InAppNotificationId id) {
    for (Listener l : listeners) {
      try {
        l.created(user, id);
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING, "stream listener failed: " + e.getClass().getSimpleName());
      }
    }
  }

  public void publishChanged(UserAccountId user) {
    for (Listener l : listeners) {
      try {
        l.changed(user);
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING, "stream listener failed: " + e.getClass().getSimpleName());
      }
    }
  }
}
