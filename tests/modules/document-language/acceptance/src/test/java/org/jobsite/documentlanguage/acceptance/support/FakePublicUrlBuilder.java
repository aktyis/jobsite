package org.jobsite.documentlanguage.acceptance.support;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.port.PublicUrlBuilder;

/** {@link PublicUrlBuilder} with base {@link #BASE}, shaped like {@code AppPublicUrlBuilder}. */
public final class FakePublicUrlBuilder implements PublicUrlBuilder {

  public static final String BASE = "https://jobsite.test";

  @Override
  public URI build(DocumentId id) {
    return URI.create(BASE + "/api/v1/public-documents/" + id.value());
  }
}
