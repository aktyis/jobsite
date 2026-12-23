package org.jobsite.notification.application.command;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.contracts.events.NotificationDeliveryFailed;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.model.RenderedMessage;
import org.jobsite.notification.domain.policy.AddressMasker;
import org.jobsite.notification.domain.policy.DeliveryRetryPolicy;
import org.jobsite.notification.domain.policy.NotificationCatalog;
import org.jobsite.notification.domain.policy.ReasonTextCatalog;
import org.jobsite.notification.domain.policy.SmsComplianceRule;
import org.jobsite.notification.domain.policy.TemplateCatalogSpec;
import org.jobsite.notification.domain.service.TemplateRenderer;

/**
 * UC1 SendDelivery (package section 7): contact by source, verification checks, render, one gateway
 * call, then the outcome on the row.
 *
 * <p>P03 (accepted for the stub gateway only): this handler runs inside the command bus
 * transaction, so a DB connection is held while the gateway is called. Before a real provider is
 * wired the call must move out of the transaction (claim, send, record outcome in separate steps);
 * the guarded gateway timeout bounds the hold until then. Deferral: P3-BC15-DEFER-P03. A rejected
 * address or a bad template fails at once; a gateway or lookup outage is retried with the backoff
 * of {@link DeliveryRetryPolicy}.
 */
public final class SendDeliveryHandler implements CommandHandler<SendDelivery, DeliveryStatus> {

  private static final System.Logger LOG = System.getLogger(SendDeliveryHandler.class.getName());

  private final CommandDependencies d;
  private final DeletionSnapshots snapshots;
  private final DeliveryRetryPolicy retry;
  private final TemplateRenderer renderer = new TemplateRenderer();

  public SendDeliveryHandler(CommandDependencies deps, DeletionSnapshots snapshots) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
    this.retry = new DeliveryRetryPolicy(deps.settings().retryMaxAttempts());
  }

  @Override
  public Class<SendDelivery> commandType() {
    return SendDelivery.class;
  }

  @Override
  public Result<DeliveryStatus> handle(SendDelivery command) {
    Optional<Delivery> found = d.deliveries().findById(command.deliveryId());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.notFound());
    }
    Delivery delivery = found.get();
    if (delivery.contactSource() == ContactSource.DELETION_SNAPSHOT) {
      // The request and the final mail share one snapshot: serialise them per seeker (same
      // advisory lock as the saga steps) and re-read, so the last one to finish sees the other's
      // outcome and the snapshot is erased exactly once, never under a pending mail.
      d.lock().lock(delivery.recipientId());
      found = d.deliveries().findById(command.deliveryId());
      if (found.isEmpty()) {
        return Result.failure(NotificationErrors.notFound());
      }
      delivery = found.get();
    }
    if (delivery.status() != DeliveryStatus.PENDING) {
      return Result.success(delivery.status());
    }
    process(delivery);
    d.deliveries().save(delivery);
    LOG.log(
        System.Logger.Level.DEBUG,
        "delivery processed: deliveryId="
            + delivery.id()
            + " channel="
            + delivery.channel()
            + " status="
            + delivery.status()
            + " attempts="
            + delivery.attempts());
    if (delivery.contactSource() == ContactSource.DELETION_SNAPSHOT
        && delivery.status() != DeliveryStatus.PENDING) {
      snapshots.eraseWhenNoMailNeedsIt(new JobSeekerId(delivery.recipientId().value()));
    }
    return Result.success(delivery.status());
  }

  private void process(Delivery delivery) {
    Instant now = d.clock().instant();
    Resolved target = resolve(delivery);
    if (target.skipCode != null) {
      delivery.markSkipped(target.skipCode, now);
      return;
    }
    if (target.retryCode != null) {
      failAttempt(delivery, target.retryCode, null, now);
      return;
    }
    String masked = AddressMasker.mask(delivery.channel(), target.address);
    Language language = target.language == null ? d.settings().defaultLanguage() : target.language;
    Result<NotificationTemplate> template = template(delivery, language);
    if (template.isFailure()) {
      fail(delivery, template.error().code(), masked, now);
      return;
    }
    Map<String, String> params = renderParams(delivery, language);
    Result<RenderedMessage> rendered = renderer.render(template.value(), params);
    if (rendered.isFailure()) {
      fail(delivery, rendered.error().code(), masked, now);
      return;
    }
    boolean sms = delivery.channel() == Channel.SMS;
    String body = rendered.value().body();
    if (sms) {
      boolean essential = d.policy().row(delivery.type()).essential();
      body = SmsComplianceRule.finalizeBody(body, essential, language);
    }
    OutboundMessage message =
        new OutboundMessage(
            delivery.id(),
            delivery.recipientId(),
            delivery.templateKey(),
            delivery.channel(),
            target.address,
            template.value().language(),
            sms ? null : rendered.value().subject(),
            body,
            sms ? d.settings().smsSenderId() : null);
    Result<DeliveryReceipt> sent = send(message);
    if (sent.isSuccess()) {
      DeliveryReceipt receipt = sent.value();
      if (receipt.status() == ReceiptStatus.DELIVERED) {
        delivery.markDelivered(now, masked, receipt.providerMessageId());
      } else {
        delivery.markSent(now, masked, receipt.providerMessageId());
      }
      return;
    }
    if (sent.error().kind() == ErrorKind.VALIDATION) {
      fail(delivery, NotificationErrors.ADDRESS_REJECTED, masked, now);
    } else {
      failAttempt(delivery, NotificationErrors.GATEWAY_UNAVAILABLE, masked, now);
    }
  }

  private Result<DeliveryReceipt> send(OutboundMessage message) {
    try {
      return d.gateway().send(message);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "gateway threw: deliveryId="
              + message.deliveryId()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(
          Error.unavailable(NotificationErrors.GATEWAY_UNAVAILABLE, "gateway failure"));
    }
  }

  private void failAttempt(Delivery delivery, String code, String masked, Instant now) {
    Optional<Instant> next = retry.nextAttempt(delivery.attempts() + 1, now);
    if (next.isPresent()) {
      delivery.retryLater(code, next.get(), masked);
    } else {
      fail(delivery, code, masked, now);
    }
  }

  private void fail(Delivery delivery, String code, String masked, Instant now) {
    delivery.markFailed(code, now, masked);
    d.events().publish(failedEvent(delivery, code));
  }

  static NotificationDeliveryFailed failedEvent(Delivery delivery, String code) {
    return new NotificationDeliveryFailed(delivery.id().value(), delivery.channel().name(), code);
  }

  // ------------------------------------------------------------------ contact

  private record Resolved(String address, Language language, String skipCode, String retryCode) {}

  private Resolved resolve(Delivery delivery) {
    if (delivery.contactSource() == ContactSource.DELETION_SNAPSHOT) {
      Optional<DeletionConfirmation> snapshot =
          d.deletions().findById(new JobSeekerId(delivery.recipientId().value()));
      String email = snapshot.map(DeletionConfirmation::email).orElse(null);
      if (email == null || email.isBlank()) {
        return new Resolved(null, null, NotificationErrors.NO_CONTACT, null);
      }
      return new Resolved(email, snapshot.get().preferredLanguage(), null, null);
    }
    Result<Optional<RecipientContact>> found = d.contacts().find(delivery.recipientId());
    if (found.isFailure()) {
      return new Resolved(null, null, null, NotificationErrors.RECIPIENT_LOOKUP_UNAVAILABLE);
    }
    if (found.value().isEmpty()) {
      return new Resolved(null, null, NotificationErrors.NO_CONTACT, null);
    }
    RecipientContact c = found.value().get();
    if (delivery.channel() == Channel.SMS) {
      if (c.mobile() == null || c.mobile().isBlank()) {
        return new Resolved(null, null, NotificationErrors.NO_CONTACT, null);
      }
      if (!c.mobileVerified()) {
        return new Resolved(null, null, NotificationErrors.MOBILE_NOT_VERIFIED, null);
      }
      return new Resolved(c.mobile(), c.preferredLanguage(), null, null);
    }
    if (c.email() == null || c.email().isBlank()) {
      return new Resolved(null, null, NotificationErrors.NO_CONTACT, null);
    }
    if (!c.emailVerified()) {
      return new Resolved(null, null, NotificationErrors.EMAIL_NOT_VERIFIED, null);
    }
    return new Resolved(c.email(), c.preferredLanguage(), null, null);
  }

  // ------------------------------------------------------------------ content

  private Result<NotificationTemplate> template(Delivery delivery, Language language) {
    Optional<NotificationTemplate> found =
        d.templates().find(delivery.templateKey(), delivery.channel(), language);
    if (found.isEmpty()) {
      for (Language other : List.of(Language.AR, Language.EN)) {
        found = d.templates().find(delivery.templateKey(), delivery.channel(), other);
        if (found.isPresent()) {
          break;
        }
      }
    }
    return found
        .map(Result::success)
        .orElseGet(() -> Result.failure(NotificationErrors.templateNotFound()));
  }

  private Map<String, String> renderParams(Delivery delivery, Language language) {
    Map<String, String> params =
        new HashMap<>(ReasonTextCatalog.forRendering(delivery.type(), delivery.params(), language));
    if (TemplateCatalogSpec.DIGEST.equals(delivery.templateKey())) {
      params.put("items", digestItems(delivery, language));
    }
    return params;
  }

  private String digestItems(Delivery delivery, Language language) {
    StringBuilder text = new StringBuilder();
    for (DigestItem item : d.digestItems().findByDigestDelivery(delivery.id())) {
      NotificationCatalog.Entry entry = NotificationCatalog.of(item.type());
      Optional<NotificationTemplate> t =
          d.templates().find(entry.templateKey(), Channel.IN_APP, language);
      if (t.isEmpty()) {
        t = d.templates().find(entry.templateKey(), Channel.EMAIL, language);
      }
      String line =
          t.map(x ->
                  renderer.renderLenient(
                      x, ReasonTextCatalog.forRendering(item.type(), item.params(), language)))
              .map(r -> r.subject() == null ? r.body() : r.subject())
              .orElse(item.type().name());
      if (!text.isEmpty()) {
        text.append('\n');
      }
      text.append(line);
    }
    return text.toString();
  }
}
