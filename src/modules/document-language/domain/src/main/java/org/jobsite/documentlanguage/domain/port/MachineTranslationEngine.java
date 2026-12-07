package org.jobsite.documentlanguage.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.domain.model.EngineTranslation;

/**
 * Outbound ACL to machine translation (package §5.1); the Phase 1 stub returns {@code (text,
 * false)}.
 */
public interface MachineTranslationEngine {

  Result<EngineTranslation> translate(String text, Language source, Language target);
}
