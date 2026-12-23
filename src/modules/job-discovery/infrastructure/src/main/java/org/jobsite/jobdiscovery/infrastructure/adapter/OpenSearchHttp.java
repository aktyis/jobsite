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
  private final Duration searchTimeout;
  private final String authorization;

  /**
   * Optional connection settings (all disabled by default): basic credentials or an API key (never
   * logged), a PEM-free JKS/PKCS12 truststore for TLS, and a short budget for the user-facing
   * search.
   */
  public record Settings(
      String username,
      String password,
      String apiKey,
      String truststorePath,
      String truststorePassword,
      Duration searchTimeout) {}

  public OpenSearchHttp(String baseUrl, ObjectMapper mapper, Duration requestTimeout) {
    this(baseUrl, mapper, requestTimeout, new Settings(null, null, null, null, null, null));
  }

  public OpenSearchHttp(
      String baseUrl, ObjectMapper mapper, Duration requestTimeout, Settings settings) {
    String url = Objects.requireNonNull(baseUrl, "baseUrl");
    this.baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    this.mapper = Objects.requireNonNull(mapper, "mapper");
    this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
    this.searchTimeout =
        settings.searchTimeout() == null ? Duration.ofSeconds(3) : settings.searchTimeout();
    this.authorization = authorization(settings);
    HttpClient.Builder builder =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3));
    if (has(settings.truststorePath())) {
      builder.sslContext(sslContext(settings));
    }
    this.client = builder.build();
  }

  private static boolean has(String s) {
    return s != null && !s.isBlank();
  }

  private static String authorization(Settings s) {
    if (has(s.apiKey())) {
      return "ApiKey " + s.apiKey();
    }
    if (has(s.username())) {
      String raw = s.username() + ":" + (s.password() == null ? "" : s.password());
      return "Basic "
          + java.util.Base64.getEncoder()
              .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    return null;
  }

  private static javax.net.ssl.SSLContext sslContext(Settings s) {
    try {
      char[] pw = s.truststorePassword() == null ? null : s.truststorePassword().toCharArray();
      java.security.KeyStore store =
          java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());
      try (var in = java.nio.file.Files.newInputStream(java.nio.file.Path.of(s.truststorePath()))) {
        store.load(in, pw);
      }
      var tmf =
          javax.net.ssl.TrustManagerFactory.getInstance(
              javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
      tmf.init(store);
      var ctx = javax.net.ssl.SSLContext.getInstance("TLS");
      ctx.init(null, tmf.getTrustManagers(), null);
      return ctx;
    } catch (java.security.GeneralSecurityException | IOException e) {
      throw new IllegalStateException("cannot load the OpenSearch truststore", e);
    }
  }

  /** The budget of the user-facing search (short, unlike the admin and reconcile calls). */
  public Duration searchTimeout() {
    return searchTimeout;
  }

  /** The request header value, for tests; null when no credentials are configured. */
  String authorizationHeader() {
    return authorization;
  }

  public ObjectMapper mapper() {
    return mapper;
  }

  /** Sends a request; {@code body} may be null. */
  public Reply send(String method, String path, JsonNode body) {
    return send(method, path, body, requestTimeout);
  }

  /** Sends a request with its own time budget. */
  public Reply send(String method, String path, JsonNode body, Duration timeout) {
    try {
      HttpRequest.BodyPublisher publisher =
          body == null
              ? HttpRequest.BodyPublishers.noBody()
              : HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body));
      HttpRequest.Builder rb =
          HttpRequest.newBuilder(URI.create(baseUrl + path))
              .timeout(timeout)
              .header("Content-Type", "application/json");
      if (authorization != null) {
        rb.header("Authorization", authorization);
      }
      HttpRequest request = rb.method(method, publisher).build();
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
