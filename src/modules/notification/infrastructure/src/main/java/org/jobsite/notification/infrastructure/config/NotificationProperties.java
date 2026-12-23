package org.jobsite.notification.infrastructure.config;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.notification.*} (package section 5.4; the names are a contract with the
 * integration tests): {@code delivery.enabled}, {@code digest.enabled}, {@code sweeper.enabled},
 * {@code unsubscribe.hmac-secret}, {@code unsubscribe.base-url}, {@code channel-policy}.
 */
@ConfigurationProperties("jobsite.notification")
public record NotificationProperties(
    Delivery delivery,
    Digest digest,
    Sweeper sweeper,
    Retry retry,
    Integer maxPerUserPerDay,
    Integer deletionSnapshotMaxDays,
    String channelPolicy,
    Gateway gateway,
    Sms sms,
    Unsubscribe unsubscribe,
    Sse sse,
    Language defaultLanguage) {

  public NotificationProperties {
    delivery = delivery == null ? new Delivery(null, null, null, null) : delivery;
    digest = digest == null ? new Digest(null, null, null, null) : digest;
    sweeper = sweeper == null ? new Sweeper(null, null) : sweeper;
    retry = retry == null ? new Retry(null) : retry;
    maxPerUserPerDay = maxPerUserPerDay == null ? 20 : maxPerUserPerDay;
    deletionSnapshotMaxDays = deletionSnapshotMaxDays == null ? 30 : deletionSnapshotMaxDays;
    channelPolicy =
        channelPolicy == null || channelPolicy.isBlank()
            ? "classpath:notification/channel-policy.yml"
            : channelPolicy;
    gateway = gateway == null ? new Gateway(null) : gateway;
    sms = sms == null ? new Sms(null) : sms;
    unsubscribe = unsubscribe == null ? new Unsubscribe(null, null) : unsubscribe;
    sse = sse == null ? new Sse(null, null, null) : sse;
    defaultLanguage = defaultLanguage == null ? Language.AR : defaultLanguage;
  }

  /** The delivery worker. */
  public record Delivery(Boolean enabled, Duration poll, Integer batch, Duration lease) {
    public Delivery {
      enabled = enabled == null || enabled;
      poll = poll == null ? Duration.ofSeconds(2) : poll;
      batch = batch == null ? 50 : batch;
      lease = lease == null ? Duration.ofMinutes(15) : lease;
    }
  }

  /** The digest scheduler (cron in UTC). */
  public record Digest(Boolean enabled, String cron, Integer batch, Integer maxBatches) {
    public Digest {
      batch = batch == null ? 200 : batch;
      maxBatches = maxBatches == null ? 50 : maxBatches;
      enabled = enabled == null || enabled;
      cron = cron == null || cron.isBlank() ? "0 0 5 * * *" : cron;
    }
  }

  /** The snapshot sweeper (cron in UTC). */
  public record Sweeper(Boolean enabled, String cron) {
    public Sweeper {
      enabled = enabled == null || enabled;
      cron = cron == null || cron.isBlank() ? "0 30 5 * * *" : cron;
    }
  }

  /** Retry policy. */
  public record Retry(Integer maxAttempts) {
    public Retry {
      maxAttempts = maxAttempts == null ? 5 : maxAttempts;
    }
  }

  /** The provider gateway guard. */
  public record Gateway(Duration timeout) {
    public Gateway {
      timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
    }
  }

  /** SMS settings. */
  public record Sms(String senderId) {
    public Sms {
      senderId = senderId == null || senderId.isBlank() ? "JobSite" : senderId;
    }
  }

  /** Unsubscribe link settings. */
  public record Unsubscribe(String hmacSecret, String baseUrl) {
    public Unsubscribe {
      baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://localhost:3000" : baseUrl;
    }
  }

  /** Server-sent events limits. */
  public record Sse(Duration timeout, Integer maxConnectionsPerUser, Duration heartbeat) {
    public Sse {
      timeout = timeout == null ? Duration.ofMinutes(30) : timeout;
      maxConnectionsPerUser = maxConnectionsPerUser == null ? 5 : maxConnectionsPerUser;
      heartbeat = heartbeat == null ? Duration.ofSeconds(25) : heartbeat;
    }
  }
}
