package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Port to BC-03: text translation between the two supported languages. */
public interface Translator {
  Result<String> translate(String text, Language from, Language to);
}
