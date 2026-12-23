package org.jobsite.jobdiscovery.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.contracts.api.ExpandedQueryView;
import org.jobsite.cvjobanalysis.contracts.api.QueryTermView;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.jobdiscovery.domain.model.TermOrigin;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.contracts.api.RecommendedJobView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

class UpstreamAdaptersTest {

  private final BoundedCalls calls = new BoundedCalls(2, "test");

  @AfterEach
  void close() {
    calls.close();
  }

  private static <T> ObjectProvider<T> provider(Class<T> type, T bean) {
    DefaultListableBeanFactory f = new DefaultListableBeanFactory();
    f.registerSingleton("bean", bean);
    return f.getBeanProvider(type);
  }

  private static JobPostingId job(int n) {
    return new JobPostingId(new UUID(1L, n));
  }

  private static final JobSeekerId SEEKER = new JobSeekerId(new UUID(2L, 1L));

  // ------------------------------------------------------------------ BoundedCalls

  @Test
  void callReturnsValueAndWrapsFailures() {
    assertThat(calls.call(Duration.ofSeconds(1), () -> 42)).isEqualTo(42);
    assertThatThrownBy(() ->
            calls.call(
                Duration.ofSeconds(1),
                () -> {
                  throw new IllegalStateException("boom");
                }))
        .isInstanceOf(BoundedCalls.BudgetException.class)
        .hasCauseInstanceOf(IllegalStateException.class);
  }

  @Test
  void callThatExceedsItsBudgetIsCancelled() throws Exception {
    CountDownLatch started = new CountDownLatch(1);
    AtomicInteger interrupted = new AtomicInteger();
    long t0 = System.nanoTime();
    assertThatThrownBy(() ->
            calls.call(
                Duration.ofMillis(100),
                () -> {
                  started.countDown();
                  try {
                    Thread.sleep(5000);
                  } catch (InterruptedException e) {
                    interrupted.incrementAndGet();
                  }
                  return 1;
                }))
        .isInstanceOf(BoundedCalls.BudgetException.class)
        .hasMessageContaining("budget");
    assertThat(Duration.ofNanos(System.nanoTime() - t0)).isLessThan(Duration.ofSeconds(2));
    assertThat(started.await(1, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
    for (int i = 0; i < 50 && interrupted.get() == 0; i++) {
      Thread.sleep(20);
    }
    assertThat(interrupted.get()).isEqualTo(1);
  }

  @Test
  void aFullPoolRejectsAtOnce() throws Exception {
    CountDownLatch release = new CountDownLatch(1);
    CountDownLatch busy = new CountDownLatch(2);
    List<Thread> holders = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      Thread t =
          new Thread(() ->
              calls.call(
                  Duration.ofSeconds(10),
                  () -> {
                    busy.countDown();
                    release.await();
                    return 1;
                  }));
      t.start();
      holders.add(t);
    }
    assertThat(busy.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
    long t0 = System.nanoTime();
    assertThatThrownBy(() -> calls.call(Duration.ofSeconds(5), () -> 1))
        .isInstanceOf(BoundedCalls.BudgetException.class)
        .hasMessageContaining("no free thread");
    assertThat(Duration.ofNanos(System.nanoTime() - t0)).isLessThan(Duration.ofSeconds(1));
    release.countDown();
    for (Thread t : holders) {
      t.join(2000);
    }
  }

  // ------------------------------------------------------------------ BC-11

  @Test
  void matchPercentagesCapsIdsAtTwoHundredAndDropsDuplicates() {
    RankedResultsReader reader = mock(RankedResultsReader.class);
    when(reader.matchPercentages(any(), anyCollection())).thenReturn(Map.of(job(1), 55));
    var adapter =
        new MatchingQueryAdapter(
            provider(RankedResultsReader.class, reader), calls, Duration.ofSeconds(1));
    List<JobPostingId> ids200 = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      ids200.add(job(i));
    }
    var r = adapter.matchPercentages(SEEKER, ids200);
    assertThat(r.isSuccess()).isTrue();
    assertThat(r.value()).containsEntry(job(1), 55);
    org.mockito.ArgumentCaptor<java.util.Collection<JobPostingId>> cap =
        org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
    verify(reader).matchPercentages(eq(SEEKER), cap.capture());
    assertThat(cap.getValue()).hasSize(200);

    List<JobPostingId> ids201 = new ArrayList<>(ids200);
    ids201.add(job(200));
    ids201.add(job(0));
    adapter.matchPercentages(SEEKER, ids201);
    org.mockito.ArgumentCaptor<java.util.Collection<JobPostingId>> cap2 =
        org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
    org.mockito.Mockito.verify(reader, org.mockito.Mockito.times(2))
        .matchPercentages(eq(SEEKER), cap2.capture());
    assertThat(cap2.getAllValues().get(1)).hasSize(200).doesNotContain(job(200));
    assertThat(MatchingQueryAdapter.MAX_IDS).isEqualTo(200);
  }

  @Test
  void matchingFailureTimeoutAndSlowAnswerAreUnavailable() {
    RankedResultsReader reader = mock(RankedResultsReader.class);
    when(reader.matchPercentages(any(), anyCollection())).thenThrow(new IllegalStateException("x"));
    when(reader.recommendedJobs(any(), anyInt()))
        .thenAnswer(inv -> {
          Thread.sleep(3000);
          return List.of();
        });
    var adapter =
        new MatchingQueryAdapter(
            provider(RankedResultsReader.class, reader), calls, Duration.ofMillis(150));
    var a = adapter.matchPercentages(SEEKER, List.of(job(1)));
    assertThat(a.isFailure()).isTrue();
    assertThat(a.error().code()).isEqualTo("JOB_DISCOVERY_MATCHING_UNAVAILABLE");
    var b = adapter.recommendedJobs(SEEKER, 5);
    assertThat(b.isFailure()).isTrue();
    assertThat(b.error().code()).isEqualTo("JOB_DISCOVERY_MATCHING_UNAVAILABLE");
  }

  @Test
  void recommendedJobsAreMapped() {
    RankedResultsReader reader = mock(RankedResultsReader.class);
    when(reader.recommendedJobs(SEEKER, 5))
        .thenReturn(
            List.of(new RecommendedJobView(job(7), 81, "STRONG", "CONTENT_BASED", List.of())));
    var adapter =
        new MatchingQueryAdapter(
            provider(RankedResultsReader.class, reader), calls, Duration.ofSeconds(1));
    var r = adapter.recommendedJobs(SEEKER, 5);
    assertThat(r.value())
        .singleElement()
        .satisfies(j -> {
          assertThat(j.jobPostingId()).isEqualTo(job(7));
          assertThat(j.matchPercentage()).isEqualTo(81);
        });
  }

  // ------------------------------------------------------------------ BC-09

  @Test
  void queryUnderstandingMapsTermsAndFallsBackOnUnknownOrigin() {
    QueryUnderstanding qu = mock(QueryUnderstanding.class);
    when(qu.expand("acc", Language.EN))
        .thenReturn(
            new ExpandedQueryView(
                "acc",
                Language.EN,
                List.of(
                    new QueryTermView("acc", Language.EN, "EXACT", 1.0),
                    new QueryTermView("book", Language.EN, "SYNONYM", 0.7),
                    new QueryTermView("\u0645", Language.AR, "TRANSLATION", 0.7),
                    new QueryTermView("odd", Language.EN, "MYSTERY", 0.5)),
                List.of("S1"),
                List.of("O1"),
                new TaxonomyVersion(1),
                true));
    var adapter =
        new QueryUnderstandingAdapter(
            provider(QueryUnderstanding.class, qu), calls, Duration.ofSeconds(1));
    var r = adapter.expand("acc", Language.EN);
    assertThat(r.isSuccess()).isTrue();
    var q = r.value();
    assertThat(q.degraded()).isTrue();
    assertThat(q.terms())
        .extracting(t -> t.origin())
        .containsExactly(
            TermOrigin.EXACT, TermOrigin.SYNONYM, TermOrigin.TRANSLATION, TermOrigin.SYNONYM);
    assertThat(q.terms()).extracting(t -> t.weight()).containsExactly(1.0, 0.7, 0.7, 0.5);
    assertThat(q.relatedSkills()).extracting(s -> s.value()).containsExactly("S1");
    assertThat(q.relatedOccupations()).extracting(o -> o.value()).containsExactly("O1");
  }

  @Test
  void queryUnderstandingFailureAndTimeoutAreUnavailable() {
    QueryUnderstanding qu = mock(QueryUnderstanding.class);
    when(qu.expand("slow", Language.EN))
        .thenAnswer(inv -> {
          Thread.sleep(3000);
          return null;
        });
    when(qu.expand("bad", Language.EN)).thenThrow(new IllegalStateException("x"));
    var adapter =
        new QueryUnderstandingAdapter(
            provider(QueryUnderstanding.class, qu), calls, Duration.ofMillis(150));
    for (String k : List.of("slow", "bad")) {
      var r = adapter.expand(k, Language.EN);
      assertThat(r.isFailure()).isTrue();
      assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_EXPANSION_UNAVAILABLE");
    }
    Map<String, Object> unused = new HashMap<>();
    assertThat(unused).isEmpty();
  }
}
