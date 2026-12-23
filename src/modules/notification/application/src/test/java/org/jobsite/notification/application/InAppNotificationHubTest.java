package org.jobsite.notification.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.junit.jupiter.api.Test;

class InAppNotificationHubTest {

  private static final UserAccountId USER = new UserAccountId(UUID.randomUUID());
  private static final InAppNotificationId ID = new InAppNotificationId(UUID.randomUUID());

  private static final class Recording implements InAppNotificationHub.Listener {
    final List<String> calls = new ArrayList<>();

    @Override
    public void created(UserAccountId user, InAppNotificationId id) {
      calls.add("created");
    }

    @Override
    public void changed(UserAccountId user) {
      calls.add("changed");
    }
  }

  @Test
  void listenersAreNotifiedUntilUnregistered() {
    InAppNotificationHub hub = new InAppNotificationHub();
    Recording r = new Recording();
    hub.register(r);
    hub.publishCreated(USER, ID);
    hub.publishChanged(USER);
    assertThat(r.calls).containsExactly("created", "changed");
    hub.unregister(r);
    hub.publishCreated(USER, ID);
    hub.publishChanged(USER);
    assertThat(r.calls).hasSize(2);
  }

  @Test
  void aFailingListenerDoesNotStopTheOthers() {
    InAppNotificationHub hub = new InAppNotificationHub();
    hub.register(
        new InAppNotificationHub.Listener() {
          @Override
          public void created(UserAccountId user, InAppNotificationId id) {
            throw new IllegalStateException("boom");
          }

          @Override
          public void changed(UserAccountId user) {
            throw new IllegalStateException("boom");
          }
        });
    Recording r = new Recording();
    hub.register(r);
    hub.publishCreated(USER, ID);
    hub.publishChanged(USER);
    assertThat(r.calls).containsExactly("created", "changed");
  }
}
