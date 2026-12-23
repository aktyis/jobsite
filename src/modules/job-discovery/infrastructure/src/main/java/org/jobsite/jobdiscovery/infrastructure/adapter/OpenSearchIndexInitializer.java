package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Objects;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

/**
 * Creates the versioned indices behind their aliases after startup (package 11.2). Not fatal by
 * default (P06): when OpenSearch is down the module starts anyway and the initializer keeps
 * retrying in the background until it succeeds. With {@code init-fatal=true} the first failure
 * stops the start.
 */
public final class OpenSearchIndexInitializer {

  private static final System.Logger LOG =
      System.getLogger(OpenSearchIndexInitializer.class.getName());
  private static final long RETRY_MILLIS = 5_000;

  private final OpenSearchHttp http;
  private final IndexMappings mappings;
  private final boolean fatal;
  private volatile boolean done;

  public OpenSearchIndexInitializer(OpenSearchHttp http, boolean fatal) {
    this.http = Objects.requireNonNull(http, "http");
    this.mappings = new IndexMappings(http.mapper());
    this.fatal = fatal;
  }

  /** True once both aliases exist. */
  public boolean isDone() {
    return done;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onReady() {
    if (fatal) {
      ensureIndices();
      return;
    }
    Thread t = new Thread(this::retryUntilDone, "job-discovery-index-init");
    t.setDaemon(true);
    t.start();
  }

  private void retryUntilDone() {
    while (!done && !Thread.currentThread().isInterrupted()) {
      try {
        ensureIndices();
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "index initialisation failed, retrying: " + e.getClass().getSimpleName());
        try {
          Thread.sleep(RETRY_MILLIS);
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
        }
      }
    }
  }

  /** Creates what is missing; safe to call repeatedly. */
  public void ensureIndices() {
    ensure(
        IndexMappings.LISTINGS_ALIAS,
        IndexMappings.LISTINGS_INDEX,
        mappings.listings(IndexMappings.LISTINGS_ALIAS));
    ensure(
        IndexMappings.QUERIES_ALIAS,
        IndexMappings.QUERIES_INDEX,
        mappings.queries(IndexMappings.QUERIES_ALIAS));
    done = true;
  }

  private void ensure(String alias, String index, ObjectNode definition) {
    if (http.send("HEAD", "/" + alias, null).status() == 200) {
      return;
    }
    var created = http.send("PUT", "/" + index, definition);
    if (created.ok()) {
      return;
    }
    String type = created.body().path("error").path("type").asText();
    if (!"resource_already_exists_exception".equals(type)) {
      throw new OpenSearchHttp.OpenSearchException(
          "creating index " + index + " answered " + created.status());
    }
    ObjectNode actions = http.mapper().createObjectNode();
    actions
        .putArray("actions")
        .addObject()
        .putObject("add")
        .put("index", index)
        .put("alias", alias);
    http.require("POST", "/_aliases", actions);
  }
}
