package org.jobsite.content.application;

import java.time.Clock;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.port.RichTextSanitizer;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;

/**
 * Everything the BC-06 handlers need (Foundations §5.6, trace TS-1). No identity-access type
 * (AC-BC06-24).
 *
 * @param reader the CMS port (uncached; the module adds the cache)
 * @param helpFeedback the feedback store
 * @param cache the cache store
 * @param sanitizer rich text sanitizer
 * @param settings module settings
 * @param clock clock
 * @param ids id generator
 */
public record ContentDependencies(
    ContentReader reader,
    HelpFeedbackRepository helpFeedback,
    ContentCache cache,
    RichTextSanitizer sanitizer,
    ContentSettings settings,
    Clock clock,
    IdGenerator ids) {}
