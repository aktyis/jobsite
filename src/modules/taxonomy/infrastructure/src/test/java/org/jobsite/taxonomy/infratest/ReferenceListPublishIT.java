package org.jobsite.taxonomy.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeReferenceItemChangeCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Code review BC-02 B1 (P3-BC02-B1): a release that frees an order of an ordered reference list and
 * reuses it in the same release publishes (201) despite the {@code ux_ref_item_order} backstop.
 */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ReferenceListPublishIT {

  private static final Actor ADMIN = TestActors.admin(true);
  private static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";

  @Autowired JdbcClient jdbc;
  @Autowired CommandBus commands;
  @Autowired TaxonomyReader reader;
  @Autowired MockMvc mvc;
  @Autowired PlatformTransactionManager transactions;

  @BeforeEach
  void resetToBaseline() {
    new TransactionTemplate(transactions)
        .executeWithoutResult(s -> {
          jdbc.sql("SET LOCAL session_replication_role = replica").update();
          for (String sql :
              List.of(
                  "DELETE FROM taxonomy.proposed_change",
                  "DELETE FROM taxonomy.taxonomy_change_set",
                  "DELETE FROM taxonomy.taxonomy_release_change WHERE version > 1",
                  "DELETE FROM taxonomy.taxonomy_release WHERE version > 1",
                  "DELETE FROM taxonomy.reference_list_item WHERE introduced_in_version > 1",
                  "UPDATE taxonomy.reference_list_item SET status = 'ACTIVE',"
                      + " retired_in_version = NULL WHERE list_key = 'LANGUAGE_LEVEL'",
                  "UPDATE taxonomy.reference_list_item SET sort_order = CASE code"
                      + " WHEN 'BASIC' THEN 1 WHEN 'INTERMEDIATE' THEN 2"
                      + " WHEN 'ADVANCED' THEN 3 WHEN 'FLUENT' THEN 4 ELSE 5 END"
                      + " WHERE list_key = 'LANGUAGE_LEVEL'")) {
            jdbc.sql(sql).update();
          }
        });
  }

  @Test
  void retireAndReuseOrderPublishes() throws Exception {
    ok(
        commands.send(
            new ProposeRetireCommand(
                TaxonomyItemType.REFERENCE_ITEM, "LANGUAGE_LEVEL:BASIC", null, ADMIN)));
    ok(
        commands.send(
            new ProposeAddReferenceItemCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "A1", "أ1", "A1", 1, Map.of(), ADMIN)));

    mvc.perform(post("/api/v1/taxonomy-releases").header("X-Stub-User", ADMIN_HEADER))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.version").value(2));

    List<ReferenceItemView> items =
        reader.referenceList(ReferenceListKey.LANGUAGE_LEVEL, true).orElseThrow().items();
    assertThat(items)
        .filteredOn(i -> i.status() == TaxonomyItemStatus.ACTIVE)
        .extracting(i -> i.code() + "@" + i.order())
        .containsExactlyInAnyOrder("A1@1", "INTERMEDIATE@2", "ADVANCED@3", "FLUENT@4", "NATIVE@5");
    assertThat(items)
        .filteredOn(i -> i.code().equals("BASIC"))
        .singleElement()
        .extracting(ReferenceItemView::status)
        .isEqualTo(TaxonomyItemStatus.RETIRED);
  }

  @Test
  void reorderExistingAndAddOnFreedOrderPublishes() throws Exception {
    ok(
        commands.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "BASIC", 6, null, ADMIN)));
    ok(
        commands.send(
            new ProposeAddReferenceItemCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "A1", "أ1", "A1", 1, Map.of(), ADMIN)));

    mvc.perform(post("/api/v1/taxonomy-releases").header("X-Stub-User", ADMIN_HEADER))
        .andExpect(status().isCreated());

    assertThat(activeOrders())
        .containsExactlyInAnyOrder(
            "A1@1", "INTERMEDIATE@2", "ADVANCED@3", "FLUENT@4", "NATIVE@5", "BASIC@6");
  }

  @Test
  void chainReorderAmongExistingItemsPublishes() throws Exception {
    // NATIVE 5 -> 6, FLUENT 4 -> 5, BASIC 1 -> 4: each target is taken until the next one moves.
    ok(
        commands.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "NATIVE", 6, null, ADMIN)));
    ok(
        commands.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "FLUENT", 5, null, ADMIN)));
    ok(
        commands.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.LANGUAGE_LEVEL, "BASIC", 4, null, ADMIN)));

    mvc.perform(post("/api/v1/taxonomy-releases").header("X-Stub-User", ADMIN_HEADER))
        .andExpect(status().isCreated());

    assertThat(activeOrders())
        .containsExactlyInAnyOrder(
            "INTERMEDIATE@2", "ADVANCED@3", "BASIC@4", "FLUENT@5", "NATIVE@6");
  }

  private List<String> activeOrders() {
    return jdbc.sql(
            "SELECT code || '@' || sort_order FROM taxonomy.reference_list_item"
                + " WHERE list_key = 'LANGUAGE_LEVEL' AND status = 'ACTIVE'")
        .query(String.class)
        .list();
  }

  private static void ok(Result<?> r) {
    assertThat(r.isSuccess())
        .as("expected success, was %s", r.isSuccess() ? "" : r.error().code())
        .isTrue();
  }
}
