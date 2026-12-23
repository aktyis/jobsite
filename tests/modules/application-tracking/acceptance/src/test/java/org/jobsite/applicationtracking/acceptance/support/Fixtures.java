package org.jobsite.applicationtracking.acceptance.support;

import java.net.URI;
import java.util.List;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;

/** Constants and small builders shared by the acceptance tests. */
public final class Fixtures {

  /** A recognisable value inside every fake profile body: it must never reach a log line. */
  public static final String PROFILE_MARKER = "profile-body-marker-4711";

  public static final String JOB_TITLE = "Backend Engineer (confidential-title-9)";
  public static final String EMPLOYER_NAME = "Acme Trading";
  public static final URI BACKLINK = URI.create("https://partner.example/jobs/42");

  /** The employer-facing names the client must never receive (G-XQ-33, INV-BC13-14). */
  public static final List<String> PERSONAL_DATA_WORDS =
      List.of("name", "email", "mobile", "phone", "gender", "contact");

  public static final List<ApplicationStatus> TARGETS =
      List.of(
          ApplicationStatus.VIEWED,
          ApplicationStatus.SHORTLISTED,
          ApplicationStatus.HIRED,
          ApplicationStatus.REJECTED);

  private Fixtures() {}

  /** A valid JSON body of a confirmed profile (no name, no contact). */
  public static String profileJson(String text) {
    return "{\"schema\":1,\"skills\":[\"JAVA\"],\"note\":\"" + text + "\"}";
  }

  public static URI cvUrl(String id) {
    return URI.create("https://files.example/cv/" + id + "?sig=secret-signature-" + id);
  }
}
