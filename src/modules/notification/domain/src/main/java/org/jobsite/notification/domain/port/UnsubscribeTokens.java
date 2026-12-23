package org.jobsite.notification.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.UnsubscribeClaim;

/** Signed unsubscribe tokens (HMAC in the infrastructure). */
public interface UnsubscribeTokens {

  String issue(UserAccountId user, NotificationType type);

  Optional<UnsubscribeClaim> verify(String token);

  /** The link a user clicks for the token. */
  String urlFor(String token);
}
