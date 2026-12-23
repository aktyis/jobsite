package org.jobsite.partnerintegration.domain.port;

import java.net.URI;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Port to the partner onboarding guide article of BC-06 (XR-18). */
public interface OnboardingGuideLink {

  Optional<URI> findOnboardingGuide(Language lang);
}
