package org.jobsite.content.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.ContentErrors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Mutation audit T6: ContentQueries forwards the kind and never returns null. */
@Tag("BC-06")
class ContentQueryServiceTest {

  private final List<Query<?>> asked = new ArrayList<>();
  private Result<?> answer = Result.success(List.of());

  private final QueryBus bus =
      new QueryBus() {
        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> ask(Query<R> query) {
          asked.add(query);
          return (Result<R>) answer;
        }
      };

  private final ContentQueryService service = new ContentQueryService(bus);

  @Test
  void latestNewsForwardsTheKindAndClampsTheLimit() {
    service.latestNews(Optional.of(ArticleKind.NEWS), Language.EN, 50);
    service.latestNews(Optional.empty(), Language.AR, 3);
    assertThat(asked)
        .containsExactly(
            new GetLatestNews(ArticleKind.NEWS, Language.EN, 20),
            new GetLatestNews(null, Language.AR, 3));
  }

  @Test
  void failuresBecomeEmptyResultsNeverNull() {
    answer = Result.failure(ContentErrors.invalidQuery("lang is required"));
    assertThat(service.latestNews(Optional.empty(), null, 5)).isNotNull().isEmpty();
    assertThat(service.dashboardNews(AudienceRole.ALL, Optional.empty(), Optional.empty(), null, 5))
        .isNotNull()
        .isEmpty();
    assertThat(service.featuredJobPostingIds()).isNotNull().isEmpty();
    assertThat(service.findArticleUrl("s", null)).isNotNull().isEmpty();

    answer = Result.failure(ContentErrors.sourceUnavailable());
    assertThat(service.latestNews(Optional.empty(), Language.EN, 5)).isNotNull().isEmpty();
    assertThat(service.featuredJobPostingIds()).isNotNull().isEmpty();
  }

  @Test
  void nonPositiveLimitsNeverReachTheBus() {
    assertThat(service.latestNews(Optional.empty(), Language.EN, 0)).isEmpty();
    assertThat(
            service.dashboardNews(
                AudienceRole.ALL, Optional.empty(), Optional.empty(), Language.EN, -1))
        .isEmpty();
    assertThat(asked).isEmpty();
  }
}
