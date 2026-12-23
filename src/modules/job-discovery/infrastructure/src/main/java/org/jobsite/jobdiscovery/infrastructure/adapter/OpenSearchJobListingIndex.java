package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.IndexHit;
import org.jobsite.jobdiscovery.domain.model.IndexSearchResult;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;

/**
 * The listing index on OpenSearch (alias {@code job_listings}). Every change is a read, the domain
 * guard ({@link JobListingDocument#applyIfNewer} and friends, INV-BC12-02) and a write with {@code
 * if_seq_no} / {@code if_primary_term}; a concurrent write makes it start again. So the ordering
 * rules exist once, in the domain.
 */
public final class OpenSearchJobListingIndex implements JobListingIndex {

  private static final System.Logger LOG =
      System.getLogger(OpenSearchJobListingIndex.class.getName());
  private static final String DOC = "/" + IndexMappings.LISTINGS_ALIAS + "/_doc/";
  private static final int RETRIES = 6;
  private static final int PAGE = 500;

  private final OpenSearchHttp http;
  private final ListingJson json;
  private final QuerySpecTranslator translator;

  public OpenSearchJobListingIndex(OpenSearchHttp http) {
    this.http = Objects.requireNonNull(http, "http");
    this.json = new ListingJson(http.mapper());
    this.translator = new QuerySpecTranslator(http.mapper());
  }

  private record Versioned(JobListingDocument doc, long seqNo, long primaryTerm) {}

  private Optional<Versioned> get(JobPostingId id) {
    var r = http.send("GET", DOC + id.value(), null);
    if (r.status() == 404) {
      return Optional.empty();
    }
    if (!r.ok()) {
      throw new OpenSearchHttp.OpenSearchException("get listing answered " + r.status());
    }
    if (!r.body().path("found").asBoolean(false)) {
      return Optional.empty();
    }
    return Optional.of(
        new Versioned(
            json.fromJson(r.body().path("_source")),
            r.body().path("_seq_no").asLong(),
            r.body().path("_primary_term").asLong()));
  }

  @Override
  public Optional<JobListingDocument> findById(JobPostingId id) {
    return get(id).map(Versioned::doc);
  }

  @Override
  public List<JobListingDocument> findByIds(Collection<JobPostingId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    ObjectNode body = http.mapper().createObjectNode();
    ArrayNode list = body.putArray("ids");
    ids.stream().map(i -> i.value().toString()).distinct().forEach(list::add);
    JsonNode reply = http.require("POST", "/" + IndexMappings.LISTINGS_ALIAS + "/_mget", body);
    List<JobListingDocument> out = new ArrayList<>();
    for (JsonNode d : reply.path("docs")) {
      if (d.path("found").asBoolean(false)) {
        out.add(json.fromJson(d.path("_source")));
      }
    }
    return out;
  }

  @Override
  public void upsert(JobListingDocument doc) {
    for (int attempt = 0; attempt < RETRIES; attempt++) {
      Optional<Versioned> existing = get(doc.jobPostingId());
      JobListingDocument next = existing.map(v -> v.doc().applyIfNewer(doc)).orElse(doc);
      if (existing.isPresent() && next.equals(existing.get().doc())) {
        return;
      }
      if (write(doc.jobPostingId(), next, existing.orElse(null))) {
        return;
      }
    }
    throw new OpenSearchHttp.OpenSearchException("listing upsert kept conflicting");
  }

  /** Read, change, write; false when the listing is unknown. */
  private boolean modify(JobPostingId id, UnaryOperator<JobListingDocument> change) {
    for (int attempt = 0; attempt < RETRIES; attempt++) {
      Optional<Versioned> existing = get(id);
      if (existing.isEmpty()) {
        return false;
      }
      JobListingDocument next = change.apply(existing.get().doc());
      if (write(id, next, existing.get())) {
        return true;
      }
    }
    throw new OpenSearchHttp.OpenSearchException("listing update kept conflicting");
  }

  private boolean write(JobPostingId id, JobListingDocument next, Versioned existing) {
    String path =
        existing == null
            ? DOC + id.value() + "?op_type=create"
            : DOC
                + id.value()
                + "?if_seq_no="
                + existing.seqNo()
                + "&if_primary_term="
                + existing.primaryTerm();
    var r = http.send("PUT", path, json.toJson(next));
    if (r.status() == 409) {
      return false;
    }
    if (!r.ok()) {
      throw new OpenSearchHttp.OpenSearchException("writing listing answered " + r.status());
    }
    return true;
  }

  @Override
  public boolean markStatus(JobPostingId id, String status, Instant eventAt) {
    return modify(id, d -> d.markStatus(status, eventAt));
  }

  @Override
  public boolean updateDeadline(JobPostingId id, LocalDate deadline, Instant eventAt) {
    return modify(id, d -> d.withDeadline(deadline, eventAt));
  }

  @Override
  public int updateByEmployer(
      EmployerId employer, EmployerListingInfo info, URI logoUrl, Instant eventAt) {
    return forEachOfEmployer(employer, d -> d.withEmployer(info, logoUrl, eventAt));
  }

  @Override
  public int setBadgeByEmployer(EmployerId employer, boolean badge, Instant eventAt) {
    return forEachOfEmployer(employer, d -> d.withBadge(badge, eventAt));
  }

  private int forEachOfEmployer(EmployerId employer, UnaryOperator<JobListingDocument> change) {
    http.require("POST", "/" + IndexMappings.LISTINGS_ALIAS + "/_refresh", null);
    int changed = 0;
    Object[] after = null;
    while (true) {
      ObjectNode body = http.mapper().createObjectNode();
      body.put("size", PAGE);
      body.put("_source", false);
      body.putObject("query").putObject("term").put("employerId", employer.value().toString());
      body.putArray("sort").add("jobPostingId");
      if (after != null) {
        body.putArray("search_after").add((String) after[0]);
      }
      JsonNode hits =
          http.require("POST", "/" + IndexMappings.LISTINGS_ALIAS + "/_search", body)
              .path("hits")
              .path("hits");
      if (hits.isEmpty()) {
        return changed;
      }
      for (JsonNode h : hits) {
        JobPostingId id = new JobPostingId(java.util.UUID.fromString(h.path("_id").asText()));
        if (modify(id, change)) {
          changed++;
        }
        after = new Object[] {h.path("sort").get(0).asText()};
      }
      if (hits.size() < PAGE) {
        return changed;
      }
    }
  }

  @Override
  public Result<IndexSearchResult> search(IndexSearchSpec spec) {
    try {
      ObjectNode body = http.mapper().createObjectNode();
      body.put("from", spec.from());
      body.put("size", spec.size());
      body.put("track_total_hits", true);
      body.set("query", translator.query(spec.query()));
      ArrayNode sort = body.putArray("sort");
      if (spec.sort() == null) {
        sort.addObject().put("_score", "desc");
        sort.addObject().putObject("publishedAt").put("order", "desc").put("missing", "_last");
      } else {
        ObjectNode field = sort.addObject().putObject(spec.sort().field());
        field.put("order", spec.sort().ascending() ? "asc" : "desc");
        field.put("missing", "_last");
      }
      sort.addObject().put("jobPostingId", "asc");
      body.put("track_scores", true);
      var r =
          http.send(
              "POST", "/" + IndexMappings.LISTINGS_ALIAS + "/_search", body, http.searchTimeout());
      if (!r.ok()) {
        LOG.log(System.Logger.Level.WARNING, "search answered " + r.status());
        return Result.failure(JobDiscoveryErrors.searchUnavailable());
      }
      List<IndexHit> hits = new ArrayList<>();
      for (JsonNode h : r.body().path("hits").path("hits")) {
        try {
          hits.add(new IndexHit(json.fromJson(h.path("_source")), h.path("_score").asDouble(0)));
        } catch (RuntimeException e) {
          // one malformed document must not fail the whole page
          LOG.log(
              System.Logger.Level.WARNING,
              "skipping unreadable listing "
                  + h.path("_id").asText()
                  + ": "
                  + e.getClass().getSimpleName());
        }
      }
      long total = r.body().path("hits").path("total").path("value").asLong(hits.size());
      return Result.success(new IndexSearchResult(hits, total));
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "search failed: " + e.getClass().getSimpleName());
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
  }

  @Override
  public List<String> topSkillCodes(int limit) {
    ObjectNode body = http.mapper().createObjectNode();
    body.put("size", 0);
    body.putObject("query").putObject("term").put("searchable", true);
    body.putObject("aggs")
        .putObject("skills")
        .putObject("terms")
        .put("field", "skillCodes")
        .put("size", limit);
    JsonNode reply = http.require("POST", "/" + IndexMappings.LISTINGS_ALIAS + "/_search", body);
    List<String> out = new ArrayList<>();
    for (JsonNode b : reply.path("aggregations").path("skills").path("buckets")) {
      out.add(b.path("key").asText());
    }
    return out;
  }
}
