package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.infrastructure.ModuleFlywayMigrator;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * P3-KERNEL-NONTX-QUERY against PostgreSQL and a Hikari pool: a {@link
 * NonTransactionalQueryHandler} asked at top level holds no pooled connection while it runs (the
 * remote-call case), still cannot publish (K-42), and, asked inside a command handler, joins the
 * caller's transaction like any nested ask (K-47) under both transaction managers the host can
 * have.
 */
class NonTransactionalQueryIT {

  private static final ModuleId CALLER = new ModuleId("nontx-caller");
  private static final ModuleId CALLEE = new ModuleId("nontx-callee");
  private static final String TABLE = "nontx_callee.item";
  private static final Actor ADMIN =
      Actor.user(new UserAccountId(new UUID(0, 1)), Set.of(Role.ADMIN), true);

  enum Manager {
    JDBC,
    JPA
  }

  /** The JPA view of the test table (only needed to build the entity-manager factory). */
  @Entity
  @Table(schema = "nontx_callee", name = "item")
  public static class ItemEntity {
    @Id UUID id;

    protected ItemEntity() {}
  }

  @IntegrationEventType(name = "CalleePinged", version = 1, aggregateType = "Callee")
  record CalleePinged(String aggregateId) implements IntegrationEvent {}

  /**
   * What the handler observed while it ran: pool usage on entry and after its own database read,
   * i.e. while a remote call following that read would run (the BC-06 shape: read, then HTTP).
   */
  record Observed(boolean transaction, int activeOnEntry, int activeAfterRead, boolean exists) {}

  record RemoteRead(UUID id) implements Query<Observed> {}

  record PlainRead(UUID id) implements Query<Observed> {}

  record RemoteWrite(UUID id) implements Query<Observed> {}

  record RemotePublish() implements Query<Observed> {}

  record InsertThenAsk(UUID id, boolean write) implements Command<Observed> {}

  private static HikariDataSource dataSource;
  private static JdbcClient jdbc;
  private static LocalContainerEntityManagerFactoryBean emfBean;

  private final ExecutionScope scope = new ExecutionScope();
  private Manager manager;
  private EntityManager sharedEntityManager;
  private final List<MessageContext> contexts = new ArrayList<>();
  private TransactionalQueryBus queryBus;
  private TransactionalCommandBus commandBus;
  private OutboxEventPublisher calleeEvents;

  @BeforeAll
  static void start() {
    PostgresTestContainer.POSTGRES.start();
    dataSource = new HikariDataSource();
    dataSource.setJdbcUrl(PostgresTestContainer.POSTGRES.getJdbcUrl());
    dataSource.setUsername(PostgresTestContainer.POSTGRES.getUsername());
    dataSource.setPassword(PostgresTestContainer.POSTGRES.getPassword());
    dataSource.setMaximumPoolSize(3);
    new ModuleFlywayMigrator(
            dataSource, List.of(ModuleDescriptor.of(CALLER), ModuleDescriptor.of(CALLEE)))
        .migrate();
    jdbc = JdbcClient.create(dataSource);
    jdbc.sql("CREATE TABLE IF NOT EXISTS " + TABLE + " (id uuid PRIMARY KEY)").update();

    emfBean = new LocalContainerEntityManagerFactoryBean();
    emfBean.setDataSource(dataSource);
    emfBean.setPersistenceUnitName("kernel-nontx-query");
    emfBean.setManagedTypes(PersistenceManagedTypes.of(ItemEntity.class.getName()));
    emfBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
    emfBean.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none"));
    emfBean.afterPropertiesSet();
  }

  @AfterAll
  static void stop() {
    if (emfBean != null) {
      emfBean.destroy();
    }
    if (dataSource != null) {
      dataSource.close();
    }
  }

  @BeforeEach
  void clean() {
    jdbc.sql("DELETE FROM " + TABLE).update();
    jdbc.sql("DELETE FROM " + CALLEE.schema() + ".outbox").update();
  }

  private void buses(Manager manager) {
    EntityManagerFactory emf = emfBean.getObject();
    this.manager = manager;
    this.sharedEntityManager = SharedEntityManagerCreator.createSharedEntityManager(emf);
    PlatformTransactionManager transactions =
        switch (manager) {
          case JDBC -> new DataSourceTransactionManager(dataSource);
          case JPA -> new JpaTransactionManager(emf);
        };
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean(
        "caller",
        new HandlerSet(
            CALLER,
            List.of(
                command(
                    InsertThenAsk.class,
                    c -> {
                      insert(c.id());
                      return queryBus.ask(
                          c.write() ? new RemoteWrite(second(c.id())) : new RemoteRead(c.id()));
                    })),
            List.of(),
            List.of()));
    beans.addBean(
        "callee",
        new HandlerSet(
            CALLEE,
            List.of(),
            List.of(
                remote(RemoteRead.class, q -> observe(q.id())),
                plain(PlainRead.class, q -> observe(q.id())),
                remote(
                    RemoteWrite.class,
                    q -> {
                      insert(q.id());
                      return observe(q.id());
                    }),
                remote(
                    RemotePublish.class,
                    q -> {
                      calleeEvents.publish(new CalleePinged("c-1"));
                      return observe(UUID.randomUUID());
                    })),
            List.of()));
    HandlerRegistryProvider provider =
        new HandlerRegistryProvider(
            beans.getBeanProvider(HandlerSet.class), () -> Set.of(CALLER, CALLEE));
    queryBus =
        new TransactionalQueryBus(
            provider, transactions, dataSource, scope, () -> ADMIN, UUID::randomUUID);
    commandBus =
        new TransactionalCommandBus(provider, transactions, scope, () -> ADMIN, UUID::randomUUID);
    JdbcOutboxStore outbox =
        new JdbcOutboxStore(
            dataSource,
            new JacksonEventSerializer(),
            new KernelSubscriptionRegistry(provider),
            Clock.systemUTC());
    calleeEvents =
        new OutboxEventPublisher(
            CALLEE, outbox, scope, Clock.systemUTC(), UUID::randomUUID, new MessagingSignals());
  }

  /**
   * Runs inside the handler: reads through JDBC (JDBC manager) or the shared JPA entity manager
   * (JPA manager, as a Spring Data repository would) and samples the pool before and after the
   * read, i.e. during a remote call that follows it.
   */
  private Result<Observed> observe(UUID id) {
    contexts.add(scope.current().context());
    int onEntry = dataSource.getHikariPoolMXBean().getActiveConnections();
    boolean exists =
        switch (manager) {
          case JDBC ->
              JdbcClient.create(dataSource)
                      .sql("SELECT count(*) FROM " + TABLE + " WHERE id = ?")
                      .param(id)
                      .query(Long.class)
                      .single()
                  > 0;
          case JPA ->
              ((Number)
                          sharedEntityManager
                              .createNativeQuery("SELECT count(*) FROM " + TABLE + " WHERE id = ?1")
                              .setParameter(1, id)
                              .getSingleResult())
                      .longValue()
                  > 0;
        };
    int afterRead = dataSource.getHikariPoolMXBean().getActiveConnections();
    return Result.success(
        new Observed(
            TransactionSynchronizationManager.isActualTransactionActive(),
            onEntry,
            afterRead,
            exists));
  }

  private static void insert(UUID id) {
    JdbcClient.create(dataSource)
        .sql("INSERT INTO " + TABLE + " (id) VALUES (?)")
        .param(id)
        .update();
  }

  private static boolean committed(UUID id) {
    return jdbc.sql("SELECT count(*) FROM " + TABLE + " WHERE id = ?")
            .param(id)
            .query(Long.class)
            .single()
        > 0;
  }

  private static UUID second(UUID id) {
    return new UUID(id.getMostSignificantBits(), id.getLeastSignificantBits() ^ 1L);
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName(
      "a top-level ask of a NonTransactionalQueryHandler holds no pooled connection on entry nor after its own read")
  void holdsNoConnection(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();
    insert(id);

    Result<Observed> result = queryBus.ask(new RemoteRead(id));

    assertThat(result).isEqualTo(Result.success(new Observed(false, 0, 0, true)));
    assertThat(dataSource.getHikariPoolMXBean().getActiveConnections()).isZero();
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName("contrast: a plain query handler holds one connection for its whole run (K-42)")
  void plainQueryHoldsConnection(Manager manager) {
    buses(manager);

    Result<Observed> result = queryBus.ask(new PlainRead(UUID.randomUUID()));

    assertThat(result).isEqualTo(Result.success(new Observed(true, 1, 1, false)));
  }

  @Test
  @DisplayName("K-42 publishing inside a query without a transaction throws; no outbox row")
  void publishThrows() {
    buses(Manager.JDBC);

    assertThatThrownBy(() -> queryBus.ask(new RemotePublish()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("K-42");
    assertThat(
            jdbc.sql("SELECT count(*) FROM " + CALLEE.schema() + ".outbox")
                .query(Long.class)
                .single())
        .isZero();
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName(
      "nested in a command handler it joins the caller's transaction and context (K-47) and sees the uncommitted row")
  void nestedJoinsCaller(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();

    Result<Observed> result = commandBus.send(new InsertThenAsk(id, false));

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value().transaction()).isTrue();
    assertThat(result.value().exists()).isTrue();
    assertThat(committed(id)).isTrue();
    assertThat(contexts).hasSize(1);
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName("nested in a command handler a JDBC write of the callee is undone (K-47 savepoint)")
  void nestedWriteUndone(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();

    Result<Observed> result = commandBus.send(new InsertThenAsk(id, true));

    assertThat(result.isSuccess()).isTrue();
    assertThat(committed(id)).isTrue();
    assertThat(committed(second(id))).isFalse();
  }

  private static <C extends Command<Observed>> CommandHandler<C, Observed> command(
      Class<C> type, Function<C, Result<Observed>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<Observed> handle(C c) {
        return body.apply(c);
      }
    };
  }

  private static <Q extends Query<Observed>> NonTransactionalQueryHandler<Q, Observed> remote(
      Class<Q> type, Function<Q, Result<Observed>> body) {
    return new NonTransactionalQueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<Observed> handle(Q q) {
        return body.apply(q);
      }
    };
  }

  private static <Q extends Query<Observed>> QueryHandler<Q, Observed> plain(
      Class<Q> type, Function<Q, Result<Observed>> body) {
    return new QueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<Observed> handle(Q q) {
        return body.apply(q);
      }
    };
  }
}
