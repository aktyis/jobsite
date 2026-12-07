package org.jobsite.taxonomy.application.query;

import java.util.Comparator;
import java.util.List;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ProposedChange;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.jobsite.taxonomy.domain.model.TrainingProgram;

/**
 * Domain → contract mapping (BC-02 §5.5, Q-BC02-P08): the domain owns its enums; the contract enums
 * of the same names are mapped 1:1 here, together with the view records of {@code contracts.api}.
 */
public final class ContractViews {

  private ContractViews() {}

  // ------------------------------------------------------------------ enums

  public static org.jobsite.taxonomy.domain.model.SkillType toDomain(
      org.jobsite.taxonomy.contracts.api.SkillType type) {
    return type == null ? null : org.jobsite.taxonomy.domain.model.SkillType.valueOf(type.name());
  }

  public static org.jobsite.taxonomy.domain.model.TaxonomyItemType toDomain(
      org.jobsite.taxonomy.contracts.events.TaxonomyItemType type) {
    return type == null
        ? null
        : org.jobsite.taxonomy.domain.model.TaxonomyItemType.valueOf(type.name());
  }

  public static org.jobsite.taxonomy.domain.model.ReferenceListKey toDomain(
      org.jobsite.taxonomy.contracts.api.ReferenceListKey key) {
    return key == null
        ? null
        : org.jobsite.taxonomy.domain.model.ReferenceListKey.valueOf(key.name());
  }

  static org.jobsite.taxonomy.contracts.api.SkillType toContract(
      org.jobsite.taxonomy.domain.model.SkillType type) {
    return org.jobsite.taxonomy.contracts.api.SkillType.valueOf(type.name());
  }

  static org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus toContract(
      org.jobsite.taxonomy.domain.model.TaxonomyItemStatus status) {
    return org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus.valueOf(status.name());
  }

  static org.jobsite.taxonomy.contracts.api.ReferenceListKey toContract(
      org.jobsite.taxonomy.domain.model.ReferenceListKey key) {
    return org.jobsite.taxonomy.contracts.api.ReferenceListKey.valueOf(key.name());
  }

  // ------------------------------------------------------------------ views

  /** A release change as the #36 / API record (same enum names and code, U19). */
  public static TaxonomyChange change(ReleaseChange change) {
    return new TaxonomyChange(
        org.jobsite.taxonomy.contracts.events.TaxonomyItemType.valueOf(change.itemType().name()),
        change.code(),
        org.jobsite.taxonomy.contracts.events.ChangeType.valueOf(change.changeType().name()));
  }

  public static List<TaxonomyChange> changes(List<ReleaseChange> changes) {
    return changes.stream().map(ContractViews::change).toList();
  }

  public static SkillView skill(Skill s) {
    List<TermView> synonyms =
        s.synonyms().stream()
            .sorted(
                Comparator.comparing(
                        (org.jobsite.taxonomy.domain.model.LocalizedTerm t) -> t.language().name())
                    .thenComparing(org.jobsite.taxonomy.domain.model.LocalizedTerm::term))
            .map(t -> new TermView(t.language(), t.term()))
            .toList();
    return new SkillView(
        s.code(),
        s.label().ar(),
        s.label().en(),
        toContract(s.skillType()),
        toContract(s.status()),
        s.replacedBy(),
        synonyms,
        s.lastChangedInVersion());
  }

  public static OccupationView occupation(Occupation o) {
    return new OccupationView(
        o.code(),
        o.label().ar(),
        o.label().en(),
        o.parent(),
        toContract(o.status()),
        o.replacedBy());
  }

  public static TrainingProgramView trainingProgram(TrainingProgram t) {
    return new TrainingProgramView(
        t.code(),
        t.label().ar(),
        t.label().en(),
        t.provider(),
        toContract(t.status()),
        t.replacedBy());
  }

  public static ReferenceListView referenceList(ReferenceList list, boolean includeRetired) {
    List<ReferenceItemView> items =
        list.items().stream()
            .filter(i -> includeRetired || i.isActive())
            .map(i ->
                new ReferenceItemView(
                    i.code().value(),
                    i.label().ar(),
                    i.label().en(),
                    i.order(),
                    i.attributes(),
                    toContract(i.status())))
            .toList();
    return new ReferenceListView(toContract(list.key()), list.ordered(), items);
  }

  public static TaxonomyReleaseView release(TaxonomyRelease r) {
    return new TaxonomyReleaseView(r.version(), r.publishedAt(), changes(r.changes()));
  }

  public static ChangeSetView changeSet(TaxonomyChangeSet cs) {
    return new ChangeSetView(
        cs.id().value(), cs.proposals().stream().map(ContractViews::proposal).toList());
  }

  static ProposedChangeView proposal(ProposedChange p) {
    return new ProposedChangeView(
        p.id().value(),
        org.jobsite.taxonomy.contracts.events.TaxonomyItemType.valueOf(p.itemType().name()),
        p.code(),
        org.jobsite.taxonomy.contracts.events.ChangeType.valueOf(p.changeType().name()),
        p.proposedBy(),
        p.proposedAt());
  }
}
