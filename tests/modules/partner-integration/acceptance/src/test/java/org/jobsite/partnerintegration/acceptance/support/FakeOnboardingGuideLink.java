package org.jobsite.partnerintegration.acceptance.support;

import java.net.URI;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.partnerintegration.domain.port.OnboardingGuideLink;

/** Fake {@link OnboardingGuideLink} (BC-06 article URL per language, XR-18); empty when cleared. */
public final class FakeOnboardingGuideLink implements OnboardingGuideLink {

  public static final URI GUIDE_AR =
      URI.create("https://jobsite.ps/ar/help/partner-onboarding-guide");
  public static final URI GUIDE_EN =
      URI.create("https://jobsite.ps/en/help/partner-onboarding-guide");

  private final Map<Language, URI> urls = new EnumMap<>(Language.class);

  public FakeOnboardingGuideLink() {
    urls.put(Language.AR, GUIDE_AR);
    urls.put(Language.EN, GUIDE_EN);
  }

  @Override
  public synchronized Optional<URI> findOnboardingGuide(Language lang) {
    return Optional.ofNullable(urls.get(lang));
  }

  /** The guide is not visible (BC-06 degrades to empty). */
  public synchronized void clear() {
    urls.clear();
  }
}
