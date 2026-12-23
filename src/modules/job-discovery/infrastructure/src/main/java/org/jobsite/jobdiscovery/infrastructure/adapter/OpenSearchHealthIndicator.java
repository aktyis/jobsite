package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.Objects;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

/**
 * OpenSearch cluster health for {@code /actuator/health} (Foundations section 7). It is not part of
 * the liveness group and does not block readiness: the index initializer is non-fatal (P06).
 */
public final class OpenSearchHealthIndicator implements HealthIndicator {

  private final OpenSearchHttp http;

  public OpenSearchHealthIndicator(OpenSearchHttp http) {
    this.http = Objects.requireNonNull(http, "http");
  }

  @Override
  public Health health() {
    try {
      var r = http.send("GET", "/_cluster/health", null, http.searchTimeout());
      if (!r.ok()) {
        return Health.down().withDetail("status", r.status()).build();
      }
      String status = r.body().path("status").asText("unknown");
      Health.Builder b = "red".equals(status) ? Health.down() : Health.up();
      return b.withDetail("clusterStatus", status).build();
    } catch (RuntimeException e) {
      return Health.down().withDetail("error", e.getClass().getSimpleName()).build();
    }
  }
}
