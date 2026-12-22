package org.jobsite.jobposting.infrastructure.config;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code jobsite.jobposting.*} (package §13). A cron of {@code -} disables the expiry job. */
@ConfigurationProperties("jobsite.jobposting")
public record JobPostingProperties(
    ZoneId zone, Expiry expiry, Batched employerPause, Batched retiredCodeFlag) {

  public JobPostingProperties {
    zone = zone == null ? ZoneId.of("Asia/Hebron") : zone;
    expiry = expiry == null ? new Expiry(null, 0) : expiry;
    employerPause =
        withDelay(
            employerPause == null ? new Batched(null, 0) : employerPause, Duration.ofSeconds(1));
    retiredCodeFlag =
        withDelay(
            retiredCodeFlag == null ? new Batched(null, 0) : retiredCodeFlag,
            Duration.ofMinutes(1));
  }

  private static Batched withDelay(Batched b, Duration fallback) {
    return b.explicitDelay() ? b : new Batched(fallback, b.batch());
  }

  /** The hourly expiry job. */
  public record Expiry(String cron, int batch) {
    public Expiry {
      cron = cron == null || cron.isBlank() ? "0 0 * * * *" : cron;
      batch = batch <= 0 ? 100 : batch;
    }

    public boolean enabled() {
      return !"-".equals(cron);
    }
  }

  /** A fixed-delay worker with a batch size. */
  public record Batched(Duration delay, int batch) {
    private static final Duration UNSET = Duration.ofNanos(1);

    public Batched {
      delay = delay == null ? UNSET : delay;
      batch = batch <= 0 ? 50 : batch;
    }

    boolean explicitDelay() {
      return !UNSET.equals(delay);
    }
  }
}
