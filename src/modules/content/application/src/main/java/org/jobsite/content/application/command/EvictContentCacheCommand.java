package org.jobsite.content.application.command;

import org.jobsite.buildingblocks.application.Command;

/**
 * CMS webhook: evict the whole content cache (Q-BC06-PL-08). The secret is checked by the API.
 *
 * @param model CMS content type (informational)
 * @param ref changed entry (informational)
 */
public record EvictContentCacheCommand(String model, String ref) implements Command<Void> {}
