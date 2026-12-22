package org.jobsite.cvjobanalysis.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;

/** SHA-256 hex of the analysis-relevant fields of a posting (idempotency key, INV-BC09-13). */
public final class PostingFingerprint {

  private PostingFingerprint() {}

  public static String of(PostingData d) {
    StringBuilder b = new StringBuilder();
    field(b, "source", d.source());
    field(b, "employer", d.employerId());
    field(b, "title", d.title());
    field(b, "titleLanguage", d.titleLanguage());
    field(b, "summary", d.summary());
    field(b, "summaryLanguage", d.summaryLanguage());
    field(b, "occupation", d.occupation());
    List<String> skills =
        d.requiredSkills().stream()
            .map((StructuredSkill s) -> s.code().value() + ":" + s.importance())
            .sorted()
            .toList();
    field(b, "skills", skills);
    field(b, "education", d.educationLevelCode());
    field(b, "experience", d.experience());
    field(b, "arrangement", d.arrangement());
    field(b, "location", d.location());
    field(b, "salary", d.salary());
    field(b, "languages", d.languages());
    field(b, "gender", d.genderRequirement());
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(b.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is always available", e);
    }
  }

  private static void field(StringBuilder b, String name, Object value) {
    b.append(name).append('=').append(Objects.toString(value, "")).append('\u001f');
  }
}
