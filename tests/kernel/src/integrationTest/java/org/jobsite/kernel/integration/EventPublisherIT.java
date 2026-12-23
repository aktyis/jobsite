package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.kernel.integration.support.FixtureModules.ALPHA;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaNoticed;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Foundations §5.5 K-43 and K-44 (correlation during send, incl. X-Correlation-Id, §3.6). */
class EventPublisherIT extends KernelIntegrationTest {

  private static final HttpClient HTTP = HttpClient.newHttpClient();

  @Autowired EventPublisherFactory publishers;

  @Test
  @DisplayName(
      "T-KRN-144 K-43 EventPublisher.publish outside a command/handler transaction throws IllegalStateException")
  void publishOutsideTransactionFails() {
    EventPublisher alpha = publishers.forModule(ALPHA);
    String key = fresh();

    assertThatThrownBy(() -> alpha.publish(new AlphaNoticed(key)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> alpha.publishAll(List.of(new AlphaNoticed(key))))
        .isInstanceOf(IllegalStateException.class);
    assertThat(outbox("kernel_alpha", key)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-KRN-145 K-44 during send the MessageContext has a correlationId that every published envelope inherits")
  void correlationDuringSend() {
    UUID id = UUID.randomUUID();

    commandBus.send(new AlphaCreateItem(id, "correlated", Mode.SUCCEED));

    MessageContext context = probe.context("command:" + id).orElseThrow();
    assertThat(context.correlationId()).isNotNull();
    assertThat(outbox("kernel_alpha", id.toString()))
        .singleElement()
        .satisfies(row -> assertThat(row.get("correlation_id")).isEqualTo(context.correlationId()));
  }

  @Test
  @DisplayName("T-KRN-146 K-44 without an incoming correlation id each send gets a new UUID")
  void newCorrelationPerSend() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();

    commandBus.send(new AlphaCreateItem(first, "one", Mode.SUCCEED));
    commandBus.send(new AlphaCreateItem(second, "two", Mode.SUCCEED));

    assertThat(probe.context("command:" + first).orElseThrow().correlationId())
        .isNotEqualTo(probe.context("command:" + second).orElseThrow().correlationId());
  }

  @Test
  @DisplayName(
      "T-KRN-147 K-44 an incoming X-Correlation-Id becomes the correlationId of the send and is echoed")
  void incomingCorrelationHeader() throws Exception {
    UUID correlation = UUID.randomUUID();

    HttpResponse<String> response = post(Map.of("X-Correlation-Id", correlation.toString()));

    assertThat(response.statusCode()).isEqualTo(201);
    assertThat(response.headers().firstValue("X-Correlation-Id")).contains(correlation.toString());
    String itemId = response.body();
    assertThat(probe.context("command:" + itemId).orElseThrow().correlationId())
        .isEqualTo(correlation);
    assertThat(outbox("kernel_alpha", itemId))
        .singleElement()
        .satisfies(row -> assertThat(row.get("correlation_id")).isEqualTo(correlation));
  }

  @Test
  @DisplayName(
      "T-KRN-148 K-44 without X-Correlation-Id a new UUID is generated, used for the send and echoed")
  void generatedCorrelationHeader() throws Exception {
    HttpResponse<String> response = post(Map.of());

    assertThat(response.statusCode()).isEqualTo(201);
    String echoed = response.headers().firstValue("X-Correlation-Id").orElseThrow();
    UUID generated = UUID.fromString(echoed);
    String itemId = response.body();
    assertThat(outbox("kernel_alpha", itemId))
        .singleElement()
        .satisfies(row -> assertThat(row.get("correlation_id")).isEqualTo(generated));
  }

  private HttpResponse<String> post(Map<String, String> headers) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/kernel-samples"))
            .POST(HttpRequest.BodyPublishers.noBody());
    headers.forEach(request::header);
    return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
