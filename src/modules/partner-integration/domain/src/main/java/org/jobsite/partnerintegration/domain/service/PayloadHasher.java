package org.jobsite.partnerintegration.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.TaggedJob;

/**
 * SHA-256 (lower-case hex) of a job's canonical content and its source (Q-BC08-P14). The input is a
 * fixed-order, length-prefixed text encoding of the canonical job, source URL and source name;
 * {@code partnerId} and the external ref are the key and left out.
 */
public final class PayloadHasher {

  public String hash(TaggedJob tagged) {
    CanonicalJobPosting j = tagged.job();
    StringBuilder b = new StringBuilder();
    put(b, "title", j.title());
    put(b, "description", j.description());
    put(b, "inLanguage", j.inLanguage());
    put(b, "datePosted", j.datePosted());
    put(b, "validThrough", j.validThrough());
    put(b, "employmentType", j.employmentType());
    put(b, "hiringOrganizationName", j.hiringOrganizationName());
    put(b, "governorate", j.jobLocation() == null ? null : j.jobLocation().governorate());
    put(b, "locality", j.jobLocation() == null ? null : j.jobLocation().locality());
    put(b, "jobLocationType", j.jobLocationType());
    put(b, "occupationalCategory", j.occupationalCategory());
    put(b, "skills", j.skills());
    put(b, "educationRequirements", j.educationRequirements());
    put(b, "experienceMinYears", j.experienceMinYears());
    put(b, "experienceMaxYears", j.experienceMaxYears());
    put(b, "baseSalaryMin", j.baseSalaryMin() == null ? null : j.baseSalaryMin().toPlainString());
    put(b, "baseSalaryMax", j.baseSalaryMax() == null ? null : j.baseSalaryMax().toPlainString());
    put(b, "salaryCurrency", j.salaryCurrency());
    put(b, "totalJobOpenings", j.totalJobOpenings());
    put(b, "url", j.url());
    put(b, "identifier", j.identifier());
    put(b, "sourceUrl", tagged.attribution().backlinkUrl());
    put(b, "sourceName", tagged.attribution().sourceName());
    return sha256Hex(b.toString());
  }

  private static void put(StringBuilder b, String key, Object value) {
    b.append(key).append('=');
    if (value == null) {
      b.append('~');
    } else if (value instanceof List<?> list) {
      b.append('[').append(list.size()).append(':');
      for (Object element : list) {
        scalar(b, element);
      }
      b.append(']');
    } else {
      scalar(b, value);
    }
    b.append(';');
  }

  private static void scalar(StringBuilder b, Object value) {
    String text = String.valueOf(value);
    b.append(text.length()).append(':').append(text).append(',');
  }

  private static String sha256Hex(String text) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
