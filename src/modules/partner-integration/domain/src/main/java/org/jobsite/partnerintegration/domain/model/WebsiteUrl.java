package org.jobsite.partnerintegration.domain.model;

import java.net.URI;
import java.util.Locale;
import org.jobsite.buildingblocks.domain.Result;

/** Absolute http(s) website of the partner. */
public record WebsiteUrl(URI value) {

  public static final int MAX_LENGTH = 2048;

  public static Result<WebsiteUrl> of(URI value) {
    if (value == null) {
      return Result.failure(PartnerIntegrationErrors.validationFailed("website", "is required"));
    }
    String scheme = value.getScheme();
    boolean http =
        scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
    if (!value.isAbsolute() || !http || value.getHost() == null) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("website", "must be an absolute http(s) URL"));
    }
    if (value.toString().length() > MAX_LENGTH) {
      return Result.failure(PartnerIntegrationErrors.validationFailed("website", "is too long"));
    }
    return Result.success(new WebsiteUrl(value));
  }

  /**
   * Case-insensitive uniqueness key (Q-BC08-P23): the lower-cased URL with a single trailing slash
   * removed when the path is just {@code /}.
   */
  public String uniquenessKey() {
    String key = value.toString().toLowerCase(Locale.ROOT);
    boolean bareRoot =
        "/".equals(value.getRawPath())
            && value.getRawQuery() == null
            && value.getRawFragment() == null;
    return bareRoot && key.endsWith("/") ? key.substring(0, key.length() - 1) : key;
  }

  /** Host without a leading {@code www.}, the source name of imported jobs (US-51 AC1). */
  public String host() {
    String host = value.getHost().toLowerCase(Locale.ROOT);
    return host.startsWith("www.") ? host.substring(4) : host;
  }
}
