package org.jobsite.jobdiscovery.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;
import org.junit.jupiter.api.Test;

class SearchCriteriaValidatorTest {

  /** Knows S1, FIN, GOV1, LOC1, TRN1 and education BACHELOR (rank 3). */
  private static final class Tax implements TaxonomyPort {
    boolean down;

    @Override
    public boolean isActive(SkillCode code) {
      check();
      return code.value().equals("S1");
    }

    @Override
    public boolean isValidReferenceCode(ReferenceKind kind, String code) {
      check();
      return switch (kind) {
        case INDUSTRY -> code.equals("FIN");
        case GOVERNORATE -> code.equals("GOV1");
        case LOCALITY -> code.equals("LOC1");
        case TRAINING_PROGRAM -> code.equals("TRN1");
        default -> false;
      };
    }

    @Override
    public Optional<Integer> educationRank(String code) {
      check();
      return code.equals("BACHELOR") ? Optional.of(3) : Optional.empty();
    }

    @Override
    public List<FilterValue> filterValues(ReferenceKind kind, Language lang) {
      return List.of();
    }

    @Override
    public List<FilterValue> skillLabels(Collection<String> codes, Language lang) {
      return List.of();
    }

    private void check() {
      if (down) {
        throw new IllegalStateException("down");
      }
    }
  }

  private final Tax tax = new Tax();
  private final SearchCriteriaValidator v = new SearchCriteriaValidator(tax);

  private static SearchCriteria only(
      Set<Location> l,
      Set<SkillCode> s,
      Set<TrainingProgramCode> t,
      EducationLevel e,
      Set<String> sec) {
    return new SearchCriteria(null, l, null, null, null, null, s, e, t, null, sec);
  }

  @Test
  void keywordBoundaries200And201() {
    assertThat(v.validate(keywords("a".repeat(200))).isSuccess()).isTrue();
    var r = v.validate(keywords("a".repeat(201)));
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(v.validate(keywords(" " + "a".repeat(200) + " ")).isSuccess()).isTrue();
    assertThat(SearchCriteriaValidator.MAX_KEYWORDS).isEqualTo(200);
  }

  @Test
  void blankKeywordsRejectedAndKeywordsStripped() {
    assertThat(v.validate(keywords("   ")).error().code())
        .isEqualTo("JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(v.validate(keywords("  acc ")).value().keywords()).isEqualTo("acc");
    assertThat(v.validate(empty()).isSuccess()).isTrue();
  }

  @Test
  void unknownCodesAreRejectedKnownAccepted() {
    var ok =
        only(
            Set.of(new Location("GOV1", "LOC1")),
            Set.of(new SkillCode("S1")),
            Set.of(new TrainingProgramCode("TRN1")),
            null,
            Set.of("FIN"));
    assertThat(v.validate(ok).isSuccess()).isTrue();
    for (var bad :
        List.of(
            only(null, Set.of(new SkillCode("NOPE")), null, null, null),
            only(null, null, null, null, Set.of("NOPE")),
            only(Set.of(new Location("NOPE", null)), null, null, null, null),
            only(Set.of(new Location("GOV1", "NOPE")), null, null, null, null),
            only(null, null, Set.of(new TrainingProgramCode("NOPE")), null, null),
            only(null, null, null, new EducationLevel("NOPE", 0), null))) {
      var r = v.validate(bad);
      assertThat(r.isFailure()).isTrue();
      assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE");
    }
  }

  @Test
  void educationRankIsResolvedFromTaxonomy() {
    var r = v.validate(only(null, null, null, new EducationLevel("BACHELOR", 0), null));
    assertThat(r.value().educationLevel()).isEqualTo(new EducationLevel("BACHELOR", 3));
  }

  @Test
  void taxonomyOutageIsUnavailable() {
    tax.down = true;
    var r = v.validate(only(null, Set.of(new SkillCode("S1")), null, null, null));
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_TAXONOMY_UNAVAILABLE");
  }
}
