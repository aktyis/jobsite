package org.jobsite.cvjobanalysis.domain.service;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;

/** Returns a fixed analysis (or failure) for every text. */
final class ScriptedLanguageModel implements LanguageModel {

  Language dominant = Language.EN;
  final List<EntityMention> mentions = new ArrayList<>();
  Error failure;

  ScriptedLanguageModel mention(FieldSection section, String text, int confidence) {
    mentions.add(new EntityMention(section, text, mentions.size() * 10, confidence));
    return this;
  }

  @Override
  public Result<LanguageAnalysis> analyze(String text, Language hint) {
    if (failure != null) {
      return Result.failure(failure);
    }
    return Result.success(new LanguageAnalysis(dominant, List.of(), mentions));
  }
}
