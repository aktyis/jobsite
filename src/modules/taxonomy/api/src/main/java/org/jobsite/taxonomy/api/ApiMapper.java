package org.jobsite.taxonomy.api;

import java.util.List;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.taxonomy.api.dto.ChangeSetResponse;
import org.jobsite.taxonomy.api.dto.OccupationResponse;
import org.jobsite.taxonomy.api.dto.ProposedChangeResponse;
import org.jobsite.taxonomy.api.dto.ReferenceItemResponse;
import org.jobsite.taxonomy.api.dto.ReferenceListResponse;
import org.jobsite.taxonomy.api.dto.SkillResponse;
import org.jobsite.taxonomy.api.dto.TaxonomyChangeResponse;
import org.jobsite.taxonomy.api.dto.TaxonomyReleaseResponse;
import org.jobsite.taxonomy.api.dto.TermResponse;
import org.jobsite.taxonomy.api.dto.TrainingProgramResponse;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/** Contract views → REST DTOs (BC-02 §12). */
final class ApiMapper {

  private ApiMapper() {}

  static SkillResponse skill(SkillView s) {
    return new SkillResponse(
        s.code().value(),
        s.labelAr(),
        s.labelEn(),
        s.skillType().name(),
        s.status().name(),
        s.replacedBy() == null ? null : s.replacedBy().value(),
        s.synonyms().stream().map(t -> new TermResponse(t.language().name(), t.term())).toList(),
        s.lastChangedInVersion().value());
  }

  static List<SkillResponse> skills(List<SkillView> views) {
    return views.stream().map(ApiMapper::skill).toList();
  }

  static OccupationResponse occupation(OccupationView o) {
    return new OccupationResponse(
        o.code().value(),
        o.labelAr(),
        o.labelEn(),
        o.parent() == null ? null : o.parent().value(),
        o.status().name(),
        o.replacedBy() == null ? null : o.replacedBy().value());
  }

  static List<OccupationResponse> occupations(List<OccupationView> views) {
    return views.stream().map(ApiMapper::occupation).toList();
  }

  static TrainingProgramResponse trainingProgram(TrainingProgramView t) {
    return new TrainingProgramResponse(
        t.code().value(),
        t.labelAr(),
        t.labelEn(),
        t.provider(),
        t.status().name(),
        t.replacedBy() == null ? null : t.replacedBy().value());
  }

  static List<TrainingProgramResponse> trainingPrograms(List<TrainingProgramView> views) {
    return views.stream().map(ApiMapper::trainingProgram).toList();
  }

  static ReferenceListResponse referenceList(ReferenceListView l) {
    return new ReferenceListResponse(
        l.key().name(),
        l.ordered(),
        l.items().stream()
            .map(i ->
                new ReferenceItemResponse(
                    i.code(),
                    i.labelAr(),
                    i.labelEn(),
                    i.order(),
                    i.attributes(),
                    i.status().name()))
            .toList());
  }

  static TaxonomyReleaseResponse release(TaxonomyReleaseView r) {
    return new TaxonomyReleaseResponse(
        r.version().value(),
        r.publishedAt(),
        r.changes().stream()
            .map(c ->
                new TaxonomyChangeResponse(c.itemType().name(), c.code(), c.changeType().name()))
            .toList());
  }

  static Page<TaxonomyReleaseResponse> releases(Page<TaxonomyReleaseView> page) {
    return new Page<>(
        page.items().stream().map(ApiMapper::release).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static ChangeSetResponse changeSet(ChangeSetView cs) {
    return new ChangeSetResponse(
        cs.changeSetId(),
        cs.proposals().stream()
            .map(p ->
                new ProposedChangeResponse(
                    p.proposalId(),
                    p.itemType().name(),
                    p.code(),
                    p.changeType().name(),
                    p.proposedBy().value(),
                    p.proposedAt()))
            .toList());
  }
}
