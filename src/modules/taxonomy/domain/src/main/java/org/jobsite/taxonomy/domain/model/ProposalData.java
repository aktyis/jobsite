package org.jobsite.taxonomy.domain.model;

import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** The content of a proposed change (BC-02 §5.6); each kind maps to one {@link ChangeType}. */
public sealed interface ProposalData {

  /** The change type this proposal is reported as. */
  ChangeType changeType();

  /** Add a skill. */
  record AddSkill(LocalizedText label, SkillType type, Set<LocalizedTerm> synonyms, URI externalRef)
      implements ProposalData {
    public AddSkill {
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
      synonyms = LocalizedTerm.distinct(synonyms);
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.ADDED;
    }
  }

  /** Rename any item. */
  record RenameItem(LocalizedText label) implements ProposalData {
    public RenameItem {
      Objects.requireNonNull(label, "label");
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.RENAMED;
    }
  }

  /** Replace a skill's synonyms. */
  record ChangeSynonyms(Set<LocalizedTerm> synonyms) implements ProposalData {
    public ChangeSynonyms {
      synonyms = LocalizedTerm.distinct(synonyms);
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.SYNONYM_CHANGED;
    }
  }

  /** Retire any item, optionally naming its replacement (same type; code, nullable). */
  record RetireItem(String replacedBy) implements ProposalData {
    @Override
    public ChangeType changeType() {
      return ChangeType.RETIRED;
    }
  }

  /** Add an occupation under an optional parent. */
  record AddOccupation(LocalizedText label, OccupationCode parent, URI externalRef)
      implements ProposalData {
    public AddOccupation {
      Objects.requireNonNull(label, "label");
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.ADDED;
    }
  }

  /** Add a training program. */
  record AddTrainingProgram(LocalizedText label, String provider) implements ProposalData {
    public AddTrainingProgram {
      Objects.requireNonNull(label, "label");
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.ADDED;
    }
  }

  /** Add a reference item. */
  record AddReferenceItem(LocalizedText label, int order, Map<String, String> attributes)
      implements ProposalData {
    public AddReferenceItem {
      Objects.requireNonNull(label, "label");
      attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.ADDED;
    }
  }

  /** Change a reference item's order and/or attributes ({@code null} = unchanged; RENAMED). */
  record ChangeReferenceItem(Integer order, Map<String, String> attributes)
      implements ProposalData {
    public ChangeReferenceItem {
      attributes = attributes == null ? null : Map.copyOf(attributes);
    }

    @Override
    public ChangeType changeType() {
      return ChangeType.RENAMED;
    }
  }
}
