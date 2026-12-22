package org.jobsite.content.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.net.URI;
import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.jobsite.buildingblocks.infrastructure.messaging.HandlerRegistryProvider;
import org.jobsite.buildingblocks.infrastructure.messaging.TransactionalQueryBus;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.content.application.ContentApplicationModule;
import org.jobsite.content.application.ContentDependencies;
import org.jobsite.content.application.ContentSettings;
import org.jobsite.content.application.query.FindArticleUrl;
import org.jobsite.content.application.query.GetAudienceNews;
import org.jobsite.content.application.query.GetContextHelp;
import org.jobsite.content.application.query.GetDashboardNews;
import org.jobsite.content.application.query.GetFeaturedJobPostingIds;
import org.jobsite.content.application.query.GetGuidedTours;
import org.jobsite.content.application.query.GetHelpArticle;
import org.jobsite.content.application.query.GetHelpFeedbackSummary;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.application.query.GetNewsArticle;
import org.jobsite.content.application.query.GetPolicyPage;
import org.jobsite.content.application.query.ListHelpFeedbackSummaries;
import org.jobsite.content.application.query.SearchHelp;
import org.jobsite.content.application.query.SearchNews;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.jobsite.content.infrastructure.adapter.CaffeineContentCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * P3-KERNEL-NONTX-QUERY: a BC-06 query that reads the CMS (possibly over HTTP) holds no pooled
 * database connection while the reader runs; the help feedback queries, which read BC-06's own
 * tables, still run in the bus's read-only transaction. The real kernel {@link
 * TransactionalQueryBus} runs over a {@link DataSourceTransactionManager} whose {@link DataSource}
 * counts open connections; the reader and the repository record that count when they are called.
 */
@Tag("BC-06")
class ContentQueryConnectionTest {

  private static final Actor SEEKER =
      Actor.user(new UserAccountId(new UUID(0, 1)), Set.of(Role.JOB_SEEKER), false);
  private static final Actor EDITOR =
      Actor.user(new UserAccountId(new UUID(0, 2)), Set.of(Role.CONTENT_EDITOR), true);

  /** What a port saw when it was called. */
  record Seen(String call, int openConnections, boolean transaction) {}

  private final AtomicInteger open = new AtomicInteger();
  private final List<Seen> seen = new ArrayList<>();
  private TransactionalQueryBus bus;

  @BeforeEach
  void wire() {
    DataSource dataSource = countingDataSource(open);
    ContentDependencies deps =
        new ContentDependencies(
            probe(ContentReader.class),
            probe(HelpFeedbackRepository.class),
            new CaffeineContentCache(Duration.ofMinutes(1), 1_000_000),
            html -> html == null ? "" : html,
            new ContentSettings(
                URI.create("https://jobsite.example"),
                Duration.ofSeconds(60),
                Duration.ofHours(24),
                20,
                Set.of()),
            Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), ZoneOffset.UTC),
            UUID::randomUUID);
    HandlerSet handlers = ContentApplicationModule.handlers(deps);
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean("content", handlers);
    HandlerRegistryProvider provider =
        new HandlerRegistryProvider(
            beans.getBeanProvider(HandlerSet.class), () -> Set.of(ContentApplicationModule.MODULE));
    bus =
        new TransactionalQueryBus(
            provider,
            new DataSourceTransactionManager(dataSource),
            dataSource,
            new ExecutionScope(),
            () -> SEEKER,
            () -> new UUID(0, 99));
  }

  static Stream<Query<?>> cmsQueries() {
    return Stream.of(
        new SearchNews(null, null, null, null, null, null, Language.EN, 0, 10),
        new GetNewsArticle("some-news", Language.EN),
        new GetLatestNews(ArticleKind.NEWS, Language.EN, 5),
        new GetDashboardNews(SEEKER, null, null, Language.EN, 5),
        new GetAudienceNews(AudienceRole.EMPLOYER, null, null, Language.EN, 5),
        new SearchHelp(null, null, null, null, Language.EN, 0, 10),
        new GetHelpArticle("some-help", Language.EN),
        new GetContextHelp("profile", "email", Language.EN),
        new GetGuidedTours(AudienceRole.JOB_SEEKER, Language.EN),
        new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.EN),
        new GetFeaturedJobPostingIds(),
        new FindArticleUrl("some-slug", Language.EN));
  }

  static Stream<Query<?>> feedbackQueries() {
    return Stream.of(
        new GetHelpFeedbackSummary("help-1", 3, EDITOR),
        new ListHelpFeedbackSummaries("total", 0, 10, EDITOR));
  }

  @ParameterizedTest
  @MethodSource("cmsQueries")
  @DisplayName("a CMS-backed query holds no DB connection and no transaction while the reader runs")
  void cmsReadHoldsNoConnection(Query<?> query) {
    bus.ask(query);

    assertThat(seen).isNotEmpty();
    assertThat(seen)
        .allSatisfy(s -> {
          assertThat(s.call()).startsWith("ContentReader.");
          assertThat(s.openConnections()).as(s.call()).isZero();
          assertThat(s.transaction()).as(s.call()).isFalse();
        });
    assertThat(open).hasValue(0);
  }

  @ParameterizedTest
  @MethodSource("feedbackQueries")
  @DisplayName("a help feedback query still reads its tables inside the read-only transaction")
  void feedbackReadStaysTransactional(Query<?> query) {
    bus.ask(query);

    assertThat(seen)
        .singleElement()
        .satisfies(s -> {
          assertThat(s.call()).startsWith("HelpFeedbackRepository.");
          assertThat(s.openConnections()).isEqualTo(1);
          assertThat(s.transaction()).isTrue();
        });
    assertThat(open).hasValue(0);
  }

  @Test
  @DisplayName("exactly the CMS-backed handlers opt out of the transaction")
  void optedInHandlers() {
    HandlerSet handlers =
        ContentApplicationModule.handlers(
            new ContentDependencies(
                probe(ContentReader.class),
                probe(HelpFeedbackRepository.class),
                new CaffeineContentCache(Duration.ofMinutes(1), 1_000),
                html -> html,
                new ContentSettings(
                    URI.create("https://jobsite.example"),
                    Duration.ofSeconds(1),
                    Duration.ofSeconds(1),
                    1,
                    Set.of()),
                Clock.systemUTC(),
                UUID::randomUUID));

    List<Class<?>> optedIn =
        handlers.queryHandlers().stream()
            .filter(h -> h instanceof NonTransactionalQueryHandler<?, ?>)
            .<Class<?>>map(h -> h.queryType())
            .toList();

    assertThat(optedIn)
        .containsExactlyInAnyOrderElementsOf(cmsQueries().map(Object::getClass).toList());
    assertThat(handlers.queryHandlers()).hasSize(optedIn.size() + 2);
  }

  /** A port that records the connection count and transaction state on every call. */
  private <T> T probe(Class<T> port) {
    return port.cast(
        Proxy.newProxyInstance(
            port.getClassLoader(),
            new Class<?>[] {port},
            (proxy, method, args) -> {
              if (method.getDeclaringClass() == Object.class) {
                return method.getName().equals("toString") ? port.getSimpleName() : null;
              }
              seen.add(
                  new Seen(
                      port.getSimpleName() + "." + method.getName(),
                      open.get(),
                      TransactionSynchronizationManager.isActualTransactionActive()));
              return empty(method.getReturnType(), args);
            }));
  }

  private static Object empty(Class<?> type, Object[] args) {
    if (type == Optional.class) {
      return Optional.empty();
    }
    if (type == List.class) {
      return List.of();
    }
    if (type == ContentPage.class) {
      return new ContentPage<>(List.of(), 0, 10, 0);
    }
    if (type == HelpFeedbackSummary.class) {
      return new HelpFeedbackSummary((ContentRef) args[0], 0, 0, List.of());
    }
    return null;
  }

  /** A DataSource whose connections do nothing but count how many are open. */
  private static DataSource countingDataSource(AtomicInteger open) {
    return (DataSource)
        Proxy.newProxyInstance(
            DataSource.class.getClassLoader(),
            new Class<?>[] {DataSource.class},
            (proxy, method, args) -> {
              if (method.getName().equals("getConnection")) {
                open.incrementAndGet();
                return connection(open);
              }
              return defaultValue(method.getReturnType());
            });
  }

  private static Connection connection(AtomicInteger open) {
    boolean[] closed = {false};
    return (Connection)
        Proxy.newProxyInstance(
            Connection.class.getClassLoader(),
            new Class<?>[] {Connection.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "close" -> {
                    if (!closed[0]) {
                      closed[0] = true;
                      open.decrementAndGet();
                    }
                    yield null;
                  }
                  case "isClosed" -> closed[0];
                  case "getAutoCommit" -> true;
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> args[0] instanceof Connection other && sameProxy(proxy, other);
                  case "toString" -> "counting-connection";
                  default -> defaultValue(method.getReturnType());
                });
  }

  @SuppressWarnings("ReferenceEquality") // proxy identity is what equals means here
  private static boolean sameProxy(Object proxy, Object other) {
    return proxy == other;
  }

  private static Object defaultValue(Class<?> type) {
    if (type == boolean.class) {
      return false;
    }
    if (type == int.class) {
      return 0;
    }
    if (type == long.class) {
      return 0L;
    }
    return null;
  }
}
