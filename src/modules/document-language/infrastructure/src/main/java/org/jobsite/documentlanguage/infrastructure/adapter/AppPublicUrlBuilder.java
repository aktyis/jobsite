package org.jobsite.documentlanguage.infrastructure.adapter;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.port.PublicUrlBuilder;

/**
 * {@code ${jobsite.document-language.public-base-url}/api/v1/public-documents/{documentId}}
 * (package §5.1, XR-18): no token, no file name, no expiry.
 */
public class AppPublicUrlBuilder implements PublicUrlBuilder {

  public static final String PATH = "/api/v1/public-documents/";

  private final String baseUrl;

  public AppPublicUrlBuilder(String publicBaseUrl) {
    this.baseUrl = trimBase(publicBaseUrl);
  }

  @Override
  public URI build(DocumentId id) {
    return URI.create(baseUrl + PATH + id.value());
  }

  static String trimBase(String base) {
    String b = base == null ? "" : base.trim();
    while (b.endsWith("/")) {
      b = b.substring(0, b.length() - 1);
    }
    return b;
  }
}
