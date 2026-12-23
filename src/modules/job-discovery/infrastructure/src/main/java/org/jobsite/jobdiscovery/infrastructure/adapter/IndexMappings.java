package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Settings and mappings of the two indices (package 11.2). The percolator index repeats the listing
 * fields, because a stored query can only refer to mapped fields. Title and summary are analysed
 * twice: with the {@code english} analyzer (stemming) and, as sub-field {@code .ar}, with the
 * {@code arabic} analyzer.
 */
final class IndexMappings {

  static final String LISTINGS_ALIAS = "job_listings";
  static final String LISTINGS_INDEX = "job_listings_v1";
  static final String QUERIES_ALIAS = "saved_search_queries";
  static final String QUERIES_INDEX = "saved_search_queries_v1";

  private static final String DATE = "strict_date_optional_time||epoch_millis";

  private final ObjectMapper mapper;

  IndexMappings(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  ObjectNode listings(String alias) {
    ObjectNode root = base(alias);
    ObjectNode mappings = root.putObject("mappings");
    mappings.put("dynamic", "false");
    listingProperties(mappings.putObject("properties"));
    return root;
  }

  ObjectNode queries(String alias) {
    ObjectNode root = base(alias);
    ObjectNode mappings = root.putObject("mappings");
    mappings.put("dynamic", "false");
    ObjectNode p = mappings.putObject("properties");
    listingProperties(p);
    p.putObject("savedSearchId").put("type", "keyword");
    p.putObject("ownerId").put("type", "keyword");
    p.putObject("alertEnabled").put("type", "boolean");
    p.putObject("alertsSuspended").put("type", "boolean");
    p.putObject("query").put("type", "percolator");
    return root;
  }

  private ObjectNode base(String alias) {
    ObjectNode root = mapper.createObjectNode();
    ObjectNode settings = root.putObject("settings");
    settings.put("number_of_shards", 1);
    settings.put("number_of_replicas", 0);
    root.putObject("aliases").putObject(alias);
    return root;
  }

  private void listingProperties(ObjectNode p) {
    keyword(p, "jobPostingId");
    keyword(p, "status");
    keyword(p, "visibility");
    p.putObject("searchable").put("type", "boolean");
    text(p, "title");
    keyword(p, "titleLanguage");
    text(p, "summary");
    keyword(p, "employerId");
    p.putObject("companyName").put("type", "text");
    stored(p, "logoUrl");
    p.putObject("hasVerifiedBadge").put("type", "boolean");
    date(p, "badgeEventAt");
    keyword(p, "sectorCode");
    keyword(p, "governorate");
    keyword(p, "locality");
    keyword(p, "workArrangement");
    keyword(p, "contractType");
    p.putObject("salaryMin").put("type", "double");
    p.putObject("salaryMax").put("type", "double");
    keyword(p, "salaryCurrency");
    keyword(p, "occupationCode");
    keyword(p, "skillCodes");
    keyword(p, "educationLevel");
    p.putObject("educationRank").put("type", "integer");
    p.putObject("experienceMin").put("type", "integer");
    p.putObject("experienceMax").put("type", "integer");
    date(p, "deadline");
    date(p, "publishedAt");
    keyword(p, "postingSourceType");
    keyword(p, "sourceName");
    stored(p, "backlinkUrl");
    stored(p, "schemaOrgJsonLd");
    date(p, "lastEventAt");
  }

  private static void keyword(ObjectNode p, String name) {
    p.putObject(name).put("type", "keyword");
  }

  private static void date(ObjectNode p, String name) {
    ObjectNode n = p.putObject(name);
    n.put("type", "date");
    n.put("format", DATE);
  }

  /** Kept in {@code _source} only: not searchable, no doc values. */
  private static void stored(ObjectNode p, String name) {
    ObjectNode n = p.putObject(name);
    n.put("type", "keyword");
    n.put("index", false);
    n.put("doc_values", false);
  }

  private static void text(ObjectNode p, String name) {
    ObjectNode n = p.putObject(name);
    n.put("type", "text");
    n.put("analyzer", "english");
    n.putObject("fields").putObject("ar").put("type", "text").put("analyzer", "arabic");
  }
}
