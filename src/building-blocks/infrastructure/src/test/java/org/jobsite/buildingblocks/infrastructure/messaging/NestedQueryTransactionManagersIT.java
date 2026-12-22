package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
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
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * K-47 nested ask (a query asked inside a handler) under both transaction managers the host can
 * have: a plain {@link DataSourceTransactionManager} and Spring Boot's {@link
 * JpaTransactionManager} with {@code HibernateJpaDialect}, which cannot create savepoints (the
 * T-SYS-33 defect: 500 with {@code NestedTransactionNotSupportedException}). Semantics kept under
 * both: the callee joins the caller's transaction and context, sees its uncommitted rows, leaves no
 * JDBC writes behind and does not mark the caller rollback-only.
 */
class NestedQueryTransactionManagersIT {

  private static final ModuleId CALLER = new ModuleId("nested-caller");
  private static final ModuleId CALLEE = new ModuleId("nested-callee");
  private static final String TABLE = "kernel_nested_query.item";
  private static final Actor ADMIN =
      Actor.user(new UserAccountId(new UUID(0, 1)), Set.of(Role.ADMIN), true);

  enum Manager {
    JDBC,
    JPA
  }

  /** The JPA view of the test table, used to check that pending entity changes survive. */
  @Entity
  @Table(schema = "kernel_nested_query", name = "item")
  public static class ItemEntity {
    @Id UUID id;

    protected ItemEntity() {}

    ItemEntity(UUID id) {
      this.id = id;
    }
  }

  /**
   * Caller: inserts {@code id}, then runs {@code body} inside its handler and returns its result.
   */
  record Insert(UUID id, Mode mode) implements Command<Boolean> {}

  enum Mode {
    /** Nested ask sees the uncommitted row. */
    SEE,
    /** Nested ask writes a second row through JDBC; the write must be undone. */
    WRITE,
    /** Nested ask throws; the caller catches it and still commits. */
    THROW,
    /** The row is persisted as a JPA entity (not flushed), then the nested ask reads it. */
    PERSIST_ENTITY
  }

  record Exists(UUID id) implements Query<Boolean> {}

  record WriteThenExists(UUID id, UUID written) implements Query<Boolean> {}

  record Explode(UUID written) implements Query<Boolean> {}

  private static DataSource dataSource;
  private static JdbcClient jdbc;
  private static LocalContainerEntityManagerFactoryBean emfBean;

  private final ExecutionScope scope = new ExecutionScope();
  private EntityManagerFactory emf;
  private TransactionalQueryBus queryBus;
  private TransactionalCommandBus commandBus;
  private MessageContext seenByCallee;
  private MessageContext seenByCaller;

  @BeforeAll
  static void start() {
    PostgresTestContainer.POSTGRES.start();
    dataSource =
        new DriverManagerDataSource(
            PostgresTestContainer.POSTGRES.getJdbcUrl(),
            PostgresTestContainer.POSTGRES.getUsername(),
            PostgresTestContainer.POSTGRES.getPassword());
    jdbc = JdbcClient.create(dataSource);
    jdbc.sql("CREATE SCHEMA IF NOT EXISTS kernel_nested_query").update();
    jdbc.sql("CREATE TABLE IF NOT EXISTS " + TABLE + " (id uuid PRIMARY KEY)").update();

    emfBean = new LocalContainerEntityManagerFactoryBean();
    emfBean.setDataSource(dataSource);
    emfBean.setPersistenceUnitName("kernel-nested-query");
    emfBean.setManagedTypes(
        org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes.of(
            ItemEntity.class.getName()));
    emfBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
    emfBean.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none"));
    emfBean.afterPropertiesSet();
  }

  @AfterAll
  static void stop() {
    if (emfBean != null) {
      emfBean.destroy();
    }
  }

  @BeforeEach
  void clean() {
    jdbc.sql("DELETE FROM " + TABLE).update();
    emf = emfBean.getObject();
  }

  private void buses(Manager manager) {
    PlatformTransactionManager transactions =
        switch (manager) {
          case JDBC -> new DataSourceTransactionManager(dataSource);
          case JPA -> new JpaTransactionManager(emf);
        };
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean(
        "caller",
        new HandlerSet(CALLER, List.of(command(Insert.class, this::caller)), List.of(), List.of()));
    beans.addBean(
        "callee",
        new HandlerSet(
            CALLEE,
            List.of(),
            List.of(
                query(Exists.class, q -> Result.success(exists(q.id()))),
                query(
                    WriteThenExists.class,
                    q -> {
                      insert(q.written());
                      return Result.success(exists(q.id()));
                    }),
                query(
                    Explode.class,
                    q -> {
                      insert(q.written());
                      throw new IllegalArgumentException("callee bug");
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
  }

  private Result<Boolean> caller(Insert command) {
    seenByCaller = scope.current().context();
    return switch (command.mode()) {
      case SEE -> {
        insert(command.id());
        yield queryBus.ask(new Exists(command.id()));
      }
      case WRITE -> {
        insert(command.id());
        yield queryBus.ask(new WriteThenExists(command.id(), second(command.id())));
      }
      case THROW -> {
        insert(command.id());
        try {
          queryBus.ask(new Explode(second(command.id())));
          yield Result.success(false);
        } catch (IllegalArgumentException expected) {
          yield Result.success(true);
        }
      }
      case PERSIST_ENTITY -> {
        EntityManager em = EntityManagerFactoryUtils.getTransactionalEntityManager(emf);
        em.persist(new ItemEntity(command.id()));
        yield queryBus.ask(new Exists(command.id()));
      }
    };
  }

  private static UUID second(UUID id) {
    return new UUID(id.getMostSignificantBits(), id.getLeastSignificantBits() ^ 1L);
  }

  private void insert(UUID id) {
    // JdbcClient over the DataSource: uses the transaction-bound connection under both managers
    JdbcClient.create(dataSource)
        .sql("INSERT INTO " + TABLE + " (id) VALUES (?)")
        .param(id)
        .update();
  }

  private boolean exists(UUID id) {
    seenByCallee = scope.current().context();
    return JdbcClient.create(dataSource)
            .sql("SELECT count(*) FROM " + TABLE + " WHERE id = ?")
            .param(id)
            .query(Long.class)
            .single()
        > 0;
  }

  private static boolean committed(UUID id) {
    return jdbc.sql("SELECT count(*) FROM " + TABLE + " WHERE id = ?")
            .param(id)
            .query(Long.class)
            .single()
        > 0;
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName(
      "K-47 a nested ask joins the caller's transaction and context and sees its uncommitted row; the caller commits")
  void seesUncommittedRowAndCallerCommits(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();

    Result<Boolean> result = commandBus.send(new Insert(id, Mode.SEE));

    assertThat(result).isEqualTo(Result.success(true));
    assertThat(seenByCallee).isNotNull().isEqualTo(seenByCaller);
    assertThat(committed(id)).isTrue();
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName("K-47/S3 a JDBC write inside a nested ask is undone; the caller's own row commits")
  void nestedWriteIsUndone(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();

    Result<Boolean> result = commandBus.send(new Insert(id, Mode.WRITE));

    assertThat(result).isEqualTo(Result.success(true));
    assertThat(committed(id)).isTrue();
    assertThat(committed(second(id))).isFalse();
  }

  @ParameterizedTest
  @EnumSource(Manager.class)
  @DisplayName(
      "K-47 a nested ask that throws undoes its write and does not mark the caller rollback-only")
  void throwingNestedAskDoesNotPoisonCaller(Manager manager) {
    buses(manager);
    UUID id = UUID.randomUUID();

    Result<Boolean> result = commandBus.send(new Insert(id, Mode.THROW));

    assertThat(result.isSuccess()).isTrue();
    assertThat(committed(id)).isTrue();
    assertThat(committed(second(id))).isFalse();
  }

  @Test
  @DisplayName(
      "K-47 JPA: the caller's pending (unflushed) entity is visible to the nested ask and still committed")
  void pendingEntityChangesSurviveNestedAsk() {
    buses(Manager.JPA);
    UUID id = UUID.randomUUID();

    Result<Boolean> result = commandBus.send(new Insert(id, Mode.PERSIST_ENTITY));

    assertThat(result).isEqualTo(Result.success(true));
    assertThat(committed(id)).isTrue();
  }

  private static <C extends Command<R>, R> CommandHandler<C, R> command(
      Class<C> type, Function<C, Result<R>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<R> handle(C c) {
        return body.apply(c);
      }
    };
  }

  private static <Q extends Query<R>, R> QueryHandler<Q, R> query(
      Class<Q> type, Function<Q, Result<R>> body) {
    return new QueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<R> handle(Q q) {
        return body.apply(q);
      }
    };
  }
}
