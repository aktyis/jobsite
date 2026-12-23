package org.jobsite.notification.domain.policy;

import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.port.UnsubscribeTokens;

/** Every digest email carries a working unsubscribe link (INV-BC15-11). */
public final class UnsubscribeLinkRule {

  private UnsubscribeLinkRule() {}

  /** Params of a digest delivery: the item count and the signed link. */
  public static Map<String, String> digestParams(
      UnsubscribeTokens tokens, UserAccountId user, NotificationType type, int itemCount) {
    return Map.of(
        "unsubscribeUrl", tokens.urlFor(tokens.issue(user, type)),
        "itemCount", String.valueOf(itemCount));
  }
}
