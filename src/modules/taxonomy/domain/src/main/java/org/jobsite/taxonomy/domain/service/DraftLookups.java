package org.jobsite.taxonomy.domain.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.ChangeType;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.port.ItemLookup;
import org.jobsite.taxonomy.domain.port.OccupationGraph;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;

/**
 * The state "published + draft" seen at propose time: occupations added in the draft exist with
 * their parent (INV-BC02-06); items the draft adds count as ACTIVE, items it retires as RETIRED
 * (INV-BC02-04).
 */
final class DraftLookups implements OccupationGraph, ItemLookup {

  private final OccupationRepository occupations;
  private final ItemLookup published;
  private final List<Proposal> draft;

  DraftLookups(OccupationRepository occupations, ItemLookup published, List<Proposal> draft) {
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.published = Objects.requireNonNull(published, "published");
    this.draft = List.copyOf(draft);
  }

  @Override
  public boolean exists(OccupationCode code) {
    return addedOccupation(code).isPresent() || occupations.findByCode(code).isPresent();
  }

  @Override
  public Optional<OccupationCode> parentOf(OccupationCode code) {
    Optional<ProposalData.AddOccupation> added = addedOccupation(code);
    if (added.isPresent()) {
      return Optional.ofNullable(added.get().parent());
    }
    return occupations.findByCode(code).map(Occupation::parent);
  }

  @Override
  public Optional<TaxonomyItemStatus> statusOf(TaxonomyItemType type, String code) {
    for (Proposal p : draft) {
      if (p.concerns(type, code)) {
        if (p.changeType() == ChangeType.RETIRED) {
          return Optional.of(TaxonomyItemStatus.RETIRED);
        }
        if (p.changeType() == ChangeType.ADDED) {
          return Optional.of(TaxonomyItemStatus.ACTIVE);
        }
      }
    }
    return published.statusOf(type, code);
  }

  private Optional<ProposalData.AddOccupation> addedOccupation(OccupationCode code) {
    for (Proposal p : draft) {
      if (p.concerns(TaxonomyItemType.OCCUPATION, code.value())
          && p.data() instanceof ProposalData.AddOccupation add) {
        return Optional.of(add);
      }
    }
    return Optional.empty();
  }
}
