package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;

/**
 * A thin JSON-over-HTTP client of the OpenSearch REST API (no vendor client library). Every I/O
 * problem becomes an {@link OpenSearchException}; HTTP error statuses are returned to the caller
 * that knows which ones are expected.
 */
public final class OpenSearchHttp {

  /** Status and parsed body of a response. */
  public record Reply(int status, JsonNode body) {

    public boolean ok() {
      return status >= 200 && status < 300;
    }
  }

  /** An outage or an unexpected answer of OpenSearch. */
  public static final class OpenSearchException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public OpenSearchException(String message) {
      super(message);
    }

    public OpenSearchException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private final String baseUrl;
  private final ObjectMapper mapper;
  private final HttpClient client;
  private final Duration requestTimeout;

  public OpenSearchHttp(String baseUrl, ObjectMapper mapper, Duration requestTimeout) {
    String url = Objects.requireNonNull(baseUrl, "baseUrl");
    this.baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    this.mapper = Objects.requireNonNull(mapper, "mapper");
    this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
    this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  }

  public ObjectMapper mapper() {
    return mapper;
  }

  /** Sends a request; {@code body} may be null. */
  public Reply send(String method, String path, JsonNode body) {
    try {
      HttpRequest.BodyPublisher publisher =
          body == null
              ? HttpRequest.BodyPublishers.noBody()
              : HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body));
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(baseUrl + path))
              .timeout(requestTimeout)
              .header("Content-Type", "application/json")
              .method(method, publisher)
              .build();
      HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
      String text = response.body();
      JsonNode parsed =
          text == null || text.isBlank() ? mapper.createObjectNode() : mapper.readTree(text);
      return new Reply(response.statusCode(), parsed);
    } catch (IOException e) {
      throw new OpenSearchException("OpenSearch request failed: " + method + " " + path, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new OpenSearchException("OpenSearch request interrupted: " + method + " " + path, e);
    }
  }

  /** Sends a request and requires a 2xx answer. */
  public JsonNode require(String method, String path, JsonNode body) {
    Reply r = send(method, path, body);
    if (!r.ok()) {
      throw new OpenSearchException(
          "OpenSearch answered " + r.status() + " for " + method + " " + path);
    }
    return r.body();
  }
}
