package org.jobsite.notification.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.policy.TemplateCatalogSpec;
import org.jobsite.notification.domain.policy.UnsubscribeLinkRule;

/** UC1 SendDigest: one digest delivery per recipient with the unsubscribe link (INV-BC15-11). */
public final class SendDigestHandler implements CommandHandler<SendDigest, Optional<DeliveryId>> {

  private final CommandDependencies d;

  public SendDigestHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<SendDigest> commandType() {
    return SendDigest.class;
  }

  @Override
  public Result<Optional<DeliveryId>> handle(SendDigest command) {
    d.lock().lock(command.recipient());
    List<DigestItem> items = d.digestItems().findUndigested(command.recipient());
    if (items.isEmpty()) {
      return Result.success(Optional.empty());
    }
    if (d.deletions().findById(JobSeekerId.forUserAccount(command.recipient())).isPresent()) {
      d.digestItems().deleteByRecipient(command.recipient());
      return Result.success(Optional.empty());
    }
    Instant now = d.clock().instant();
    DigestItem first = items.get(0);
    Map<String, String> params =
        UnsubscribeLinkRule.digestParams(
            d.tokens(), command.recipient(), first.type(), items.size());
    Delivery digest =
        Delivery.pending(
            new DeliveryId(d.ids().newUuid()),
            command.recipient(),
            first.type(),
            Channel.EMAIL,
            TemplateCatalogSpec.DIGEST,
            params,
            null,
            ContactSource.LOOKUP,
            now);
    d.deliveries().insertIfAbsent(digest);
    for (DigestItem item : items) {
      item.markDigested(digest.id(), now);
    }
    d.digestItems().saveAll(items);
    return Result.success(Optional.of(digest.id()));
  }
}
