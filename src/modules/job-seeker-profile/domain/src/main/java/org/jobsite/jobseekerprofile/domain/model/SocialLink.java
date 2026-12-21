package org.jobsite.jobseekerprofile.domain.model;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;

/** A labelled absolute http(s) link (US-08 AC3). */
public record SocialLink(String label, URI url) {

  public SocialLink {
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(url, "url");
  }

  /** {@code _INVALID_URL} unless the url is absolute http/https with a host. */
  public static Result<SocialLink> of(String label, String url) {
    if (label == null || label.isBlank() || label.length() > 50) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    if (url == null || url.length() > 2048) {
      return Result.failure(JobSeekerProfileErrors.invalidUrl());
    }
    try {
      URI uri = new URI(url.strip());
      String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
        return Result.failure(JobSeekerProfileErrors.invalidUrl());
      }
      return Result.success(new SocialLink(label.strip(), uri));
    } catch (URISyntaxException e) {
      return Result.failure(JobSeekerProfileErrors.invalidUrl());
    }
  }
}
