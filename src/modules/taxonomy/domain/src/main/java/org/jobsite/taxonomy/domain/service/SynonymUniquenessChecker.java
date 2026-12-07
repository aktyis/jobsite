package org.jobsite.taxonomy.domain.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.port.SynonymIndex;

/**
 * INV-BC02-03 at propose time (BC-02 §7): a synonym (language + normalized term) of {@code owner}
 * must not belong to another ACTIVE skill, nor be claimed by another skill's proposal in the draft.
 * A published owner whose synonyms the draft replaces or retires no longer counts.
 */
public final class SynonymUniquenessChecker {

  public Result<Void> check(
      SkillCode owner,
      Set<LocalizedTerm> synonyms,
      SynonymIndex activeIndex,
      List<Proposal> draft) {
    Set<String> freed = new HashSet<>();
    for (Proposal p : draft) {
      if (p.itemType() == TaxonomyItemType.SKILL
          && (p.data() instanceof ProposalData.RetireItem
              || p.data() instanceof ProposalData.ChangeSynonyms)) {
        freed.add(p.code());
      }
    }
    for (LocalizedTerm term : synonyms) {
      String normalized = term.normalizedTerm();
      for (SkillCode other : activeIndex.activeOwners(term.language(), normalized)) {
        if (!other.equals(owner) && !freed.contains(other.value())) {
          return Result.failure(TaxonomyErrors.synonymConflict());
        }
      }
      for (Proposal p : draft) {
        if (p.itemType() != TaxonomyItemType.SKILL || p.code().equals(owner.value())) {
          continue;
        }
        Set<LocalizedTerm> claimed =
            switch (p.data()) {
              case ProposalData.AddSkill a -> a.synonyms();
              case ProposalData.ChangeSynonyms c -> c.synonyms();
              default -> Set.of();
            };
        if (claimed.stream().anyMatch(t -> t.matches(term.language(), normalized))) {
          return Result.failure(TaxonomyErrors.synonymConflict());
        }
      }
    }
    return Result.success();
  }
}
