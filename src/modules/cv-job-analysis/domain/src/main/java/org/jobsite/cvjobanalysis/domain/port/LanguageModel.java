package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Port to the language model (Q-BC09-S01: rule-based in Phase 1). */
public interface LanguageModel {
  Result<LanguageAnalysis> analyze(String text, Language hint);
}
