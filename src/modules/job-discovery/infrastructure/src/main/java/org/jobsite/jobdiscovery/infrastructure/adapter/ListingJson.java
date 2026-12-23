package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;

/**
 * The OpenSearch form of a {@link JobListingDocument}: every field under its package name (package
 * 5.1). Instants are written with millisecond precision (the precision of the index).
 */
final class ListingJson {

  private final ObjectMapper mapper;

  ListingJson(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  ObjectNode toJson(JobListingDocument d) {
    ObjectNode n = mapper.createObjectNode();
    n.put("jobPostingId", d.jobPostingId().value().toString());
    n.put("status", d.status());
    put(n, "visibility", d.visibility());
    n.put("searchable", d.searchable());
    put(n, "title", d.title());
    put(n, "titleLanguage", d.titleLanguage());
    put(n, "summary", d.summary());
    if (d.employerId() != null) {
      n.put("employerId", d.employerId().value().toString());
    }
    n.put("companyName", d.companyName());
    if (d.logoUrl() != null) {
      n.put("logoUrl", d.logoUrl().toString());
    }
    n.put("hasVerifiedBadge", d.hasVerifiedBadge());
    if (d.badgeEventAt() != null) {
      n.put("badgeEventAt", iso(d.badgeEventAt()));
    }
    put(n, "sectorCode", d.sectorCode());
    put(n, "governorate", d.governorate());
    put(n, "locality", d.locality());
    put(n, "workArrangement", d.workArrangement());
    put(n, "contractType", d.contractType());
    if (d.salaryMin() != null) {
      n.put("salaryMin", d.salaryMin());
    }
    if (d.salaryMax() != null) {
      n.put("salaryMax", d.salaryMax());
    }
    put(n, "salaryCurrency", d.salaryCurrency());
    put(n, "occupationCode", d.occupationCode());
    ArrayNode skills = n.putArray("skillCodes");
    d.skillCodes().forEach(skills::add);
    put(n, "educationLevel", d.educationLevel());
    if (d.educationRank() != null) {
      n.put("educationRank", d.educationRank());
    }
    if (d.experienceMin() != null) {
      n.put("experienceMin", d.experienceMin());
    }
    if (d.experienceMax() != null) {
      n.put("experienceMax", d.experienceMax());
    }
    if (d.deadline() != null) {
      n.put("deadline", d.deadline().toString());
    }
    if (d.publishedAt() != null) {
      n.put("publishedAt", iso(d.publishedAt()));
    }
    put(n, "postingSourceType", d.postingSourceType());
    put(n, "sourceName", d.sourceName());
    if (d.backlinkUrl() != null) {
      n.put("backlinkUrl", d.backlinkUrl().toString());
    }
    put(n, "schemaOrgJsonLd", d.schemaOrgJsonLd());
    n.put("lastEventAt", iso(d.lastEventAt()));
    return n;
  }

  JobListingDocument fromJson(JsonNode n) {
    List<String> skills = new ArrayList<>();
    n.path("skillCodes").forEach(s -> skills.add(s.asText()));
    return new JobListingDocument(
        new JobPostingId(UUID.fromString(n.path("jobPostingId").asText())),
        text(n, "status"),
        text(n, "visibility"),
        n.path("searchable").asBoolean(false),
        text(n, "title"),
        text(n, "titleLanguage"),
        text(n, "summary"),
        n.hasNonNull("employerId")
            ? new EmployerId(UUID.fromString(n.path("employerId").asText()))
            : null,
        text(n, "companyName"),
        n.hasNonNull("logoUrl") ? URI.create(n.path("logoUrl").asText()) : null,
        n.path("hasVerifiedBadge").asBoolean(false),
        n.hasNonNull("badgeEventAt") ? Instant.parse(n.path("badgeEventAt").asText()) : null,
        text(n, "sectorCode"),
        text(n, "governorate"),
        text(n, "locality"),
        text(n, "workArrangement"),
        text(n, "contractType"),
        decimal(n, "salaryMin"),
        decimal(n, "salaryMax"),
        text(n, "salaryCurrency"),
        text(n, "occupationCode"),
        skills,
        text(n, "educationLevel"),
        integer(n, "educationRank"),
        integer(n, "experienceMin"),
        integer(n, "experienceMax"),
        n.hasNonNull("deadline") ? LocalDate.parse(n.path("deadline").asText()) : null,
        n.hasNonNull("publishedAt") ? Instant.parse(n.path("publishedAt").asText()) : null,
        text(n, "postingSourceType"),
        text(n, "sourceName"),
        n.hasNonNull("backlinkUrl") ? URI.create(n.path("backlinkUrl").asText()) : null,
        text(n, "schemaOrgJsonLd"),
        Instant.parse(n.path("lastEventAt").asText()));
  }

  static String iso(Instant i) {
    return i.truncatedTo(ChronoUnit.MILLIS).toString();
  }

  private static void put(ObjectNode n, String field, String value) {
    if (value != null) {
      n.put(field, value);
    }
  }

  private static String text(JsonNode n, String field) {
    return n.hasNonNull(field) ? n.path(field).asText() : null;
  }

  private static Integer integer(JsonNode n, String field) {
    return n.hasNonNull(field) ? n.path(field).asInt() : null;
  }

  private static BigDecimal decimal(JsonNode n, String field) {
    return n.hasNonNull(field) ? n.path(field).decimalValue() : null;
  }
}
