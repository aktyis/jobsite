package org.jobsite.partnerintegration.infrastructure.adapter;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.partnerintegration.domain.port.OnboardingGuideLink;
import org.springframework.beans.factory.annotation.Value;

/** {@link OnboardingGuideLink} over BC-06 {@code ContentQueries.findArticleUrl} (XR-18). */
public final class OnboardingGuideLinkAdapter implements OnboardingGuideLink {

  private final ContentQueries content;
  private final String slug;

  public OnboardingGuideLinkAdapter(
      ContentQueries content,
      @Value("${jobsite.partner.onboarding-guide-slug:partner-onboarding-guide}") String slug) {
    this.content = Objects.requireNonNull(content, "content");
    this.slug = Objects.requireNonNull(slug, "slug");
  }

  @Override
  public Optional<URI> findOnboardingGuide(Language lang) {
    return content.findArticleUrl(slug, lang);
  }
}
