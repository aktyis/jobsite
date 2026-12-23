package org.jobsite.jobdiscovery.domain.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;
import org.jobsite.jobdiscovery.domain.model.QueryTerm;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SearchSuggestion;
import org.jobsite.jobdiscovery.domain.model.SuggestionType;
import org.jobsite.jobdiscovery.domain.model.TermOrigin;

/** Hints for a search without hits (US-19 AC3): similar terms and filters to remove. */
public final class NoResultSuggester {

  /** One SIMILAR_TERM per distinct non-EXACT term, one REMOVE_FILTER per active filter. */
  public List<SearchSuggestion> suggest(SearchCriteria c, ExpandedQuery q) {
    List<SearchSuggestion> out = new ArrayList<>();
    if (q != null) {
      Set<String> seen = new LinkedHashSet<>();
      for (QueryTerm t : q.terms()) {
        if (t.origin() != TermOrigin.EXACT && seen.add(t.text())) {
          out.add(new SearchSuggestion(SuggestionType.SIMILAR_TERM, t.text()));
        }
      }
    }
    remove(out, !c.locations().isEmpty(), "locations");
    remove(out, c.salaryRange() != null, "salaryRange");
    remove(out, !c.contractTypes().isEmpty(), "contractTypes");
    remove(out, c.postedWithin() != null, "postedWithin");
    remove(out, c.deadlineBefore() != null, "deadlineBefore");
    remove(out, !c.skills().isEmpty(), "skills");
    remove(out, c.educationLevel() != null, "educationLevel");
    remove(out, !c.trainings().isEmpty(), "trainings");
    remove(out, c.experienceRange() != null, "experienceRange");
    remove(out, !c.sectors().isEmpty(), "sectors");
    return out;
  }

  private static void remove(List<SearchSuggestion> out, boolean active, String component) {
    if (active) {
      out.add(new SearchSuggestion(SuggestionType.REMOVE_FILTER, component));
    }
  }
}
