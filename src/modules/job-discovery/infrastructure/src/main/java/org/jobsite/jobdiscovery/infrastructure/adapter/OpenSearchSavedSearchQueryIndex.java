package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;

/**
 * The percolator index (alias {@code saved_search_queries}). Writes refresh at once, so the next
 * percolation sees them; PostgreSQL stays the source of truth.
 */
public final class OpenSearchSavedSearchQueryIndex implements SavedSearchQueryIndex {

  private static final String ALIAS = "/" + IndexMappings.QUERIES_ALIAS;
  private static final int MAX_PERCOLATED = 10_000;
  private static final int RETRIES = 4;
  private static final int PURGE_RETRIES = 2;
  private static final java.time.Duration PURGE_TIMEOUT = java.time.Duration.ofSeconds(3);

  private final OpenSearchHttp http;
  private final ListingJson listings;
  private final QuerySpecTranslator translator;

  public OpenSearchSavedSearchQueryIndex(OpenSearchHttp http) {
    this.http = Objects.requireNonNull(http, "http");
    this.listings = new ListingJson(http.mapper());
    this.translator = new QuerySpecTranslator(http.mapper());
  }

  @Override
  public void upsert(SavedSearchQueryDocument doc) {
    ObjectNode body = http.mapper().createObjectNode();
    body.put("savedSearchId", doc.savedSearchId().value().toString());
    body.put("ownerId", doc.ownerId().value().toString());
    body.put("alertEnabled", doc.alertEnabled());
    body.put("alertsSuspended", doc.alertsSuspended());
    body.set("query", translator.query(doc.query()));
    body.put("fingerprint", doc.fingerprint());
    http.require("PUT", ALIAS + "/_doc/" + doc.savedSearchId().value() + "?refresh=true", body);
  }

  @Override
  public void delete(SavedSearchId id) {
    var r = http.send("DELETE", ALIAS + "/_doc/" + id.value() + "?refresh=true", null);
    if (!r.ok() && r.status() != 404) {
      throw new OpenSearchHttp.OpenSearchException("deleting percolator document: " + r.status());
    }
  }

  @Override
  public int deleteByOwner(JobSeekerId owner) {
    ObjectNode body = http.mapper().createObjectNode();
    body.putObject("query").putObject("term").put("ownerId", owner.value().toString());
    // runs inside the purge transaction: short budget, few retries (not the global timeout)
    for (int attempt = 0; attempt < PURGE_RETRIES; attempt++) {
      var r =
          http.send(
              "POST",
              ALIAS + "/_delete_by_query?refresh=true&conflicts=proceed",
              body,
              PURGE_TIMEOUT);
      if (r.status() == 404) {
        return 0; // the index does not exist (yet): nothing to delete
      }
      if (!r.ok()) {
        throw new OpenSearchHttp.OpenSearchException(
            "deleting percolator documents answered " + r.status());
      }
      if (r.body().path("version_conflicts").asLong(0) == 0) {
        return r.body().path("deleted").asInt(0);
      }
    }
    throw new OpenSearchHttp.OpenSearchException("deleting percolator documents kept conflicting");
  }

  @Override
  public void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
    ObjectNode body = http.mapper().createObjectNode();
    body.putObject("query").putObject("term").put("ownerId", owner.value().toString());
    ObjectNode script = body.putObject("script");
    script.put("lang", "painless");
    script.put("source", "ctx._source.alertsSuspended = params.suspended");
    script.putObject("params").put("suspended", suspended);
    for (int attempt = 0; attempt < RETRIES; attempt++) {
      JsonNode r =
          http.require("POST", ALIAS + "/_update_by_query?refresh=true&conflicts=proceed", body);
      if (r.path("version_conflicts").asLong(0) == 0) {
        return;
      }
    }
    throw new OpenSearchHttp.OpenSearchException("updating percolator documents kept conflicting");
  }

  @Override
  public List<SavedSearchId> percolate(JobListingDocument listing) {
    ObjectNode body = http.mapper().createObjectNode();
    body.put("size", MAX_PERCOLATED);
    body.put("_source", false);
    ObjectNode bool = body.putObject("query").putObject("bool");
    ObjectNode percolate = bool.putArray("must").addObject().putObject("percolate");
    percolate.put("field", "query");
    percolate.set("document", listings.toJson(listing));
    ArrayNode filter = bool.putArray("filter");
    filter.addObject().putObject("term").put("alertEnabled", true);
    filter.addObject().putObject("term").put("alertsSuspended", false);
    JsonNode r = http.require("POST", ALIAS + "/_search", body);
    List<SavedSearchId> out = new ArrayList<>();
    for (JsonNode h : r.path("hits").path("hits")) {
      out.add(new SavedSearchId(UUID.fromString(h.path("_id").asText())));
    }
    return out;
  }

  @Override
  public List<SavedSearchId> listIds(int offset, int limit) {
    ObjectNode body = http.mapper().createObjectNode();
    body.put("from", offset);
    body.put("size", limit);
    body.put("_source", false);
    body.putObject("query").putObject("match_all");
    body.putArray("sort").add("savedSearchId");
    JsonNode r = http.require("POST", ALIAS + "/_search", body);
    List<SavedSearchId> out = new ArrayList<>();
    for (JsonNode h : r.path("hits").path("hits")) {
      out.add(new SavedSearchId(UUID.fromString(h.path("_id").asText())));
    }
    return out;
  }

  @Override
  public List<Stored> listAfter(SavedSearchId after, int limit) {
    ObjectNode body = http.mapper().createObjectNode();
    body.put("size", limit);
    body.putArray("_source").add("fingerprint");
    body.putObject("query").putObject("match_all");
    body.putArray("sort").add("savedSearchId");
    if (after != null) {
      body.putArray("search_after").add(after.value().toString());
    }
    JsonNode r = http.require("POST", ALIAS + "/_search", body);
    List<Stored> out = new ArrayList<>();
    for (JsonNode h : r.path("hits").path("hits")) {
      out.add(
          new Stored(
              new SavedSearchId(UUID.fromString(h.path("_id").asText())),
              h.path("_source").path("fingerprint").asText("")));
    }
    return out;
  }
}
