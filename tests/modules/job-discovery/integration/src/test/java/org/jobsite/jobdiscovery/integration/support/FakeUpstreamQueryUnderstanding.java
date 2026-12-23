package org.jobsite.jobdiscovery.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.contracts.api.ExpandedQueryView;
import org.jobsite.cvjobanalysis.contracts.api.QueryTermView;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;

/**
 * Fake of the BC-09 {@link QueryUnderstanding}: a query expands to itself plus the registered
 * synonyms; while a latch is installed every call blocks on it.
 */
public final class FakeUpstreamQueryUnderstanding implements QueryUnderstanding {

  private final Map<String, List<QueryTermView>> extra = new ConcurrentHashMap<>();
  private volatile CountDownLatch blocker;
  private final List<String> asked = new CopyOnWriteArrayList<>();

  public void synonym(String query, String synonym) {
    extra
        .computeIfAbsent(query.toLowerCase(), k -> new CopyOnWriteArrayList<>())
        .add(new QueryTermView(synonym, Language.EN, "SYNONYM", 0.7));
  }

  public void blockOn(CountDownLatch latch) {
    blocker = latch;
  }

  public List<String> asked() {
    return List.copyOf(asked);
  }

  public void reset() {
    extra.clear();
    blocker = null;
    asked.clear();
  }

  @Override
  public ExpandedQueryView expand(String queryText, Language language) {
    asked.add(queryText);
    CountDownLatch latch = blocker;
    if (latch != null) {
      try {
        latch.await(60, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    List<QueryTermView> terms = new ArrayList<>();
    terms.add(new QueryTermView(queryText, language, "EXACT", 1.0));
    terms.addAll(extra.getOrDefault(queryText.toLowerCase(), List.of()));
    return new ExpandedQueryView(
        queryText, language, terms, List.of(), List.of(), new TaxonomyVersion(1), false);
  }
}
