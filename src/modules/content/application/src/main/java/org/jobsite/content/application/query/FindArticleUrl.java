package org.jobsite.content.application.query;

import java.net.URI;
import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Public URL of a visible article (BC-08 onboarding guide, INV-13).
 *
 * @param slug slug
 * @param lang requested language
 */
public record FindArticleUrl(String slug, Language lang) implements Query<Optional<URI>> {}
