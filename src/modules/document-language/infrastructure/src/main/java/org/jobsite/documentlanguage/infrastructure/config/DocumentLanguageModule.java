package org.jobsite.documentlanguage.infrastructure.config;

import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.documentlanguage.application.DocumentLanguageApplicationModule;

/** Identity of BC-03 Document &amp; Language Services (Foundations §3.1 fixed class). */
public final class DocumentLanguageModule {

  public static final ModuleId ID = DocumentLanguageApplicationModule.MODULE;

  private DocumentLanguageModule() {}
}
