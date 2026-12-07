package org.jobsite.documentlanguage.infrastructure.adapter;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.domain.model.EngineTranslation;
import org.jobsite.documentlanguage.domain.port.MachineTranslationEngine;

/**
 * Phase 1 MT stub (Foundations §7.3, G-XQ-22): returns the source text, {@code translated=false}.
 */
public class PassThroughTranslationEngine implements MachineTranslationEngine {

  @Override
  public Result<EngineTranslation> translate(String text, Language source, Language target) {
    return Result.success(new EngineTranslation(text, false));
  }
}
