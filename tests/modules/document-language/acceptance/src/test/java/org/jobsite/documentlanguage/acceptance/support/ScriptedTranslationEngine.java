package org.jobsite.documentlanguage.acceptance.support;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.domain.model.EngineTranslation;
import org.jobsite.documentlanguage.domain.port.MachineTranslationEngine;

/**
 * {@link MachineTranslationEngine} doubles: by default it behaves like the Phase 1 {@code
 * PassThroughTranslationEngine} ({@code (text, false)}, Foundations §7.3); it can return a real
 * translation {@code (text', true)} (T-BC03-A17), fail, or throw (engine down, INV-BC03-09).
 */
public final class ScriptedTranslationEngine implements MachineTranslationEngine {

  private enum Mode {
    PASS_THROUGH,
    TRANSLATE,
    FAIL,
    THROW
  }

  private volatile Mode mode = Mode.PASS_THROUGH;
  private volatile String translation;

  @Override
  public Result<EngineTranslation> translate(String text, Language source, Language target) {
    return switch (mode) {
      case PASS_THROUGH -> Result.success(new EngineTranslation(text, false));
      case TRANSLATE -> Result.success(new EngineTranslation(translation, true));
      case FAIL -> Result.failure(Error.unavailable("TEST_MT_ENGINE_DOWN", "MT down (test)"));
      case THROW -> throw new IllegalStateException("MT crashed (test)");
    };
  }

  public void passThrough() {
    mode = Mode.PASS_THROUGH;
  }

  public void translatesTo(String text) {
    translation = text;
    mode = Mode.TRANSLATE;
  }

  public void fails() {
    mode = Mode.FAIL;
  }

  public void throwsException() {
    mode = Mode.THROW;
  }
}
