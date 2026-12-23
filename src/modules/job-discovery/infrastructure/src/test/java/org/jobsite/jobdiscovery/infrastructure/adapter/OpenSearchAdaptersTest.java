package org.jobsite.jobdiscovery.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The OpenSearch adapters against a local stub server: headers, timeouts, purge semantics. */
class OpenSearchAdaptersTest {

  private HttpServer server;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private final List<String> authHeaders = new CopyOnWriteArrayList<>();
  private final AtomicInteger deleteStatus = new AtomicInteger(200);
  private final AtomicInteger deleteConflicts = new AtomicInteger(0);
  private volatile long searchDelayMillis = 0;
  private String url;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        ex -> {
          String path = ex.getRequestURI().getPath() + "?" + ex.getRequestURI().getQuery();
          requests.add(ex.getRequestMethod() + " " + path);
          String auth = ex.getRequestHeaders().getFirst("Authorization");
          if (auth != null) {
            authHeaders.add(auth);
          }
          ex.getRequestBody().readAllBytes();
          byte[] out;
          int status = 200;
          if (path.contains("_delete_by_query")) {
            status = deleteStatus.get();
            out =
                ("{\"deleted\":3,\"version_conflicts\":" + deleteConflicts.get() + "}")
                    .getBytes(StandardCharsets.UTF_8);
          } else if (path.contains("job_listings/_search")) {
            try {
              Thread.sleep(searchDelayMillis);
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
            }
            out =
                ("{\"hits\":{\"total\":{\"value\":2},\"hits\":["
                        + "{\"_id\":\"bad\",\"_score\":1,\"_source\":{\"jobPostingId\":\"not-a-uuid\"}}]}}")
                    .getBytes(StandardCharsets.UTF_8);
          } else if (path.contains("_cluster/health")) {
            out = "{\"status\":\"green\"}".getBytes(StandardCharsets.UTF_8);
          } else {
            out = "{}".getBytes(StandardCharsets.UTF_8);
          }
          ex.sendResponseHeaders(status, out.length);
          ex.getResponseBody().write(out);
          ex.close();
        });
    server.start();
    url = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private OpenSearchHttp http(OpenSearchHttp.Settings s) {
    return new OpenSearchHttp(url, new ObjectMapper(), Duration.ofSeconds(5), s);
  }

  private static OpenSearchHttp.Settings plain() {
    return new OpenSearchHttp.Settings(null, null, null, null, null, null);
  }

  @Test
  void noCredentialsMeansNoAuthorizationHeader() {
    http(plain()).send("GET", "/x", null);
    assertThat(authHeaders).isEmpty();
    assertThat(http(plain()).searchTimeout()).isEqualTo(Duration.ofSeconds(3));
  }

  @Test
  void basicCredentialsAndApiKeysAreSent() {
    var basic =
        http(new OpenSearchHttp.Settings("u", "p", null, null, null, Duration.ofSeconds(1)));
    basic.send("GET", "/x", null);
    assertThat(authHeaders)
        .containsExactly(
            "Basic "
                + java.util.Base64.getEncoder()
                    .encodeToString("u:p".getBytes(StandardCharsets.UTF_8)));
    assertThat(basic.searchTimeout()).isEqualTo(Duration.ofSeconds(1));
    authHeaders.clear();
    http(new OpenSearchHttp.Settings("u", "p", "KEY", null, null, null)).send("GET", "/x", null);
    assertThat(authHeaders).containsExactly("ApiKey KEY");
    assertThat(
            http(new OpenSearchHttp.Settings(" ", "p", " ", " ", null, null)).authorizationHeader())
        .isNull();
  }

  @Test
  void aMissingTruststoreFailsAtStartup() {
    assertThatThrownBy(() ->
            http(new OpenSearchHttp.Settings(null, null, null, "/no/such/store.p12", "x", null)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void purgeDeleteOfAMissingIndexIsZeroAndOtherErrorsFail() {
    var index = new OpenSearchSavedSearchQueryIndex(http(plain()));
    JobSeekerId owner = new JobSeekerId(UUID.randomUUID());
    assertThat(index.deleteByOwner(owner)).isEqualTo(3);
    deleteStatus.set(404);
    assertThat(index.deleteByOwner(owner)).isZero();
    deleteStatus.set(503);
    assertThatThrownBy(() -> index.deleteByOwner(owner))
        .isInstanceOf(OpenSearchHttp.OpenSearchException.class);
  }

  @Test
  void purgeDeleteRetriesTwiceOnConflictsThenFails() {
    var index = new OpenSearchSavedSearchQueryIndex(http(plain()));
    deleteConflicts.set(1);
    assertThatThrownBy(() -> index.deleteByOwner(new JobSeekerId(UUID.randomUUID())))
        .isInstanceOf(OpenSearchHttp.OpenSearchException.class);
    assertThat(requests.stream().filter(r -> r.contains("_delete_by_query")).count()).isEqualTo(2);
  }

  @Test
  void searchUsesTheShortBudgetAndSkipsUnreadableHits() {
    var listing =
        new OpenSearchJobListingIndex(
            http(
                new OpenSearchHttp.Settings(null, null, null, null, null, Duration.ofMillis(200))));
    IndexSearchSpec spec =
        new IndexSearchSpec(new IndexQuerySpec(List.of(), List.of()), null, 0, 10);
    var ok = listing.search(spec);
    assertThat(ok.isSuccess()).isTrue();
    assertThat(ok.value().hits()).isEmpty(); // the one hit was unreadable and skipped
    assertThat(ok.value().total()).isEqualTo(2);
    searchDelayMillis = 1500;
    long t0 = System.nanoTime();
    var slow = listing.search(spec);
    assertThat(slow.isFailure()).isTrue();
    assertThat(slow.error().code()).isEqualTo("JOB_DISCOVERY_SEARCH_UNAVAILABLE");
    assertThat(Duration.ofNanos(System.nanoTime() - t0)).isLessThan(Duration.ofMillis(1200));
  }

  @Test
  void healthIndicatorReportsUpAndDown() {
    assertThat(new OpenSearchHealthIndicator(http(plain())).health().getStatus().getCode())
        .isEqualTo("UP");
    server.stop(0);
    assertThat(new OpenSearchHealthIndicator(http(plain())).health().getStatus().getCode())
        .isEqualTo("DOWN");
  }

  @Test
  void boundedCallsCarryTheExecutionFrameToTheWorkerThread() {
    ExecutionScope scope = new ExecutionScope();
    try (var calls = new BoundedCalls(2, "frame-test", scope)) {
      UUID correlation = UUID.randomUUID();
      var frame =
          new ExecutionScope.Frame(
              new ModuleId("job-discovery"),
              ExecutionScope.Kind.QUERY,
              new MessageContext(correlation, null, Actor.guest()));
      UUID seen =
          scope.call(
              frame,
              () ->
                  calls.call(
                      Duration.ofSeconds(2), () -> scope.current().context().correlationId()));
      assertThat(seen).isEqualTo(correlation);
      // outside any frame the worker has none, and checked exceptions still surface as budget
      // errors
      assertThat(calls.call(Duration.ofSeconds(2), () -> scope.current() == null)).isTrue();
      assertThatThrownBy(() ->
              scope.call(
                  frame,
                  () ->
                      calls.call(
                          Duration.ofSeconds(2),
                          () -> {
                            throw new java.io.IOException("x");
                          })))
          .isInstanceOf(BoundedCalls.BudgetException.class)
          .hasCauseInstanceOf(java.io.IOException.class);
    }
  }

  @Test
  void listAfterReadsFingerprintsPage() {
    var index = new OpenSearchSavedSearchQueryIndex(http(plain()));
    assertThat(index.listAfter(new SavedSearchId(UUID.randomUUID()), 10)).isEmpty();
    assertThat(requests).anyMatch(r -> r.startsWith("POST /saved_search_queries/_search"));
  }
}
