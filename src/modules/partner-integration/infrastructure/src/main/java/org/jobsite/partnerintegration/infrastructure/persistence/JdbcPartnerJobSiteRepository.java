package org.jobsite.partnerintegration.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.MappingState;
import org.jobsite.partnerintegration.domain.model.OrganizationName;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.PartnerPage;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.TechnicalContact;
import org.jobsite.partnerintegration.domain.model.WebsiteUrl;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link PartnerJobSiteRepository} on plain JDBC over the {@code partner_integration} schema.
 * Optimistic locking by {@code version}; the named unique indexes become PARTNER_INTEGRATION_
 * errors; transforms are stored as jsonb ({@code DATE_FORMAT}, {@code ENUM_LOOKUP}, {@code
 * SPLIT_LIST}).
 */
public final class JdbcPartnerJobSiteRepository implements PartnerJobSiteRepository {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String COLUMNS =
      "id, organization_name, website, contact_name, contact_email, contact_phone,"
          + " contact_user_account_id, mol_recommended, status, suspension_reason, registered_at,"
          + " approved_at, version";

  private final JdbcClient jdbc;

  public JdbcPartnerJobSiteRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // ------------------------------------------------------------------ reads

  @Override
  public Optional<PartnerJobSite> findById(PartnerId id) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM partner_integration.partner_job_site WHERE id = :id")
        .param("id", id.value())
        .query((rs, n) -> row(rs))
        .optional()
        .map(this::load);
  }

  @Override
  public Optional<PartnerJobSite> findByContactUserAccountId(UserAccountId userAccountId) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM partner_integration.partner_job_site WHERE contact_user_account_id = :u")
        .param("u", userAccountId.value())
        .query((rs, n) -> row(rs))
        .optional()
        .map(this::load);
  }

  @Override
  public boolean existsByWebsiteKey(String uniquenessKey) {
    return jdbc.sql(
                "SELECT count(*) FROM partner_integration.partner_job_site WHERE"
                    + " lower(regexp_replace(website, '^([a-z]+://[^/?#]+)/$', '\\1', 'i')) = :k")
            .param("k", uniquenessKey)
            .query(Long.class)
            .single()
        > 0;
  }

  @Override
  public PartnerPage list(Set<PartnerStatus> statuses, int page, int size) {
    boolean filtered = !statuses.isEmpty();
    String where = filtered ? " WHERE status IN (:s)" : "";
    List<String> names = statuses.stream().map(PartnerStatus::name).toList();
    var count = jdbc.sql("SELECT count(*) FROM partner_integration.partner_job_site" + where);
    var list =
        jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM partner_integration.partner_job_site"
                + where
                + " ORDER BY registered_at DESC, id LIMIT :limit OFFSET :offset");
    if (filtered) {
      count = count.param("s", names);
      list = list.param("s", names);
    }
    long total = count.query(Long.class).single();
    List<PartnerJobSite> items =
        list
            .param("limit", size)
            .param("offset", (long) page * size)
            .query((rs, n) -> row(rs))
            .list()
            .stream()
            .map(this::load)
            .toList();
    return new PartnerPage(items, total);
  }

  /** The partner row before its mapping versions are read. */
  private record Row(
      PartnerId id,
      OrganizationName name,
      WebsiteUrl website,
      TechnicalContact contact,
      UserAccountId user,
      boolean mol,
      PartnerStatus status,
      String suspensionReason,
      Instant registeredAt,
      Instant approvedAt,
      long version) {}

  private static Row row(ResultSet rs) throws SQLException {
    return new Row(
        new PartnerId(rs.getObject("id", UUID.class)),
        OrganizationName.of(rs.getString("organization_name")).value(),
        WebsiteUrl.of(URI.create(rs.getString("website"))).value(),
        TechnicalContact.of(
                rs.getString("contact_name"),
                rs.getString("contact_email"),
                rs.getString("contact_phone"))
            .value(),
        new UserAccountId(rs.getObject("contact_user_account_id", UUID.class)),
        rs.getBoolean("mol_recommended"),
        PartnerStatus.valueOf(rs.getString("status")),
        rs.getString("suspension_reason"),
        instant(rs.getTimestamp("registered_at")),
        instant(rs.getTimestamp("approved_at")),
        rs.getLong("version"));
  }

  private PartnerJobSite load(Row r) {
    UUID id = r.id().value();
    Map<Integer, Set<FieldMapping>> mappingsByVersion = new HashMap<>();
    jdbc.sql(
            "SELECT version, standard_field, partner_field, transform::text AS transform"
                + " FROM partner_integration.field_mapping WHERE partner_id = :p")
        .param("p", id)
        .query(rs -> {
          mappingsByVersion
              .computeIfAbsent(rs.getInt("version"), v -> new HashSet<>())
              .add(
                  new FieldMapping(
                      rs.getString("partner_field"),
                      StandardField.valueOf(rs.getString("standard_field")),
                      readTransform(rs.getString("transform"))));
        });
    List<DataMappingVersion> versions =
        jdbc.sql(
                "SELECT version, state, saved_at, activated_at, retired_at"
                    + " FROM partner_integration.data_mapping_version WHERE partner_id = :p"
                    + " ORDER BY version")
            .param("p", id)
            .query((rs, n) ->
                DataMappingVersion.restore(
                    rs.getInt("version"),
                    mappingsByVersion.getOrDefault(rs.getInt("version"), Set.of()),
                    MappingState.valueOf(rs.getString("state")),
                    instant(rs.getTimestamp("saved_at")),
                    instant(rs.getTimestamp("activated_at")),
                    instant(rs.getTimestamp("retired_at"))))
            .list();
    return PartnerJobSite.restore(
        r.id(),
        r.name(),
        r.website(),
        r.contact(),
        r.user(),
        r.mol(),
        r.status(),
        r.suspensionReason(),
        versions,
        r.registeredAt(),
        r.approvedAt(),
        r.version());
  }

  // ------------------------------------------------------------------ writes

  @Override
  public Result<Void> add(PartnerJobSite partner) {
    try {
      bind(
              jdbc.sql(
                  "INSERT INTO partner_integration.partner_job_site ("
                      + COLUMNS
                      + ") VALUES (:id, :name, :website, :contactName, :contactEmail,"
                      + " :contactPhone, :user, :mol, :status, :reason, :registeredAt,"
                      + " :approvedAt, 0)"),
              partner)
          .update();
      writeVersions(partner, Set.of());
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  @Override
  public Result<Void> save(PartnerJobSite partner) {
    try {
      int updated =
          bind(
                  jdbc.sql(
                      "UPDATE partner_integration.partner_job_site SET organization_name = :name,"
                          + " website = :website, contact_name = :contactName,"
                          + " contact_email = :contactEmail, contact_phone = :contactPhone,"
                          + " contact_user_account_id = :user, mol_recommended = :mol,"
                          + " status = :status, suspension_reason = :reason,"
                          + " registered_at = :registeredAt, approved_at = :approvedAt,"
                          + " version = version + 1 WHERE id = :id AND version = :version"),
                  partner)
              .param("version", partner.version())
              .update();
      if (updated == 0) {
        throw new OptimisticLockingFailureException(
            "PartnerJobSite " + partner.id().value() + " was changed concurrently");
      }
      Map<Integer, String> existing = new HashMap<>();
      jdbc.sql(
              "SELECT version, state FROM partner_integration.data_mapping_version"
                  + " WHERE partner_id = :p")
          .param("p", partner.id().value())
          .query(rs -> {
            existing.put(rs.getInt("version"), rs.getString("state"));
          });
      writeVersions(partner, existing.keySet(), existing);
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  private void writeVersions(PartnerJobSite partner, Set<Integer> known) {
    writeVersions(partner, known, Map.of());
  }

  /** New versions are inserted; changed ones updated, retirements before activations. */
  private void writeVersions(
      PartnerJobSite partner, Set<Integer> known, Map<Integer, String> storedState) {
    UUID id = partner.id().value();
    List<DataMappingVersion> ordered = new ArrayList<>(partner.mappings());
    ordered.sort((a, b) -> {
      int byState =
          Boolean.compare(a.state() == MappingState.ACTIVE, b.state() == MappingState.ACTIVE);
      return byState != 0 ? byState : Integer.compare(a.version(), b.version());
    });
    for (DataMappingVersion v : ordered) {
      if (!known.contains(v.version())) {
        jdbc.sql(
                "INSERT INTO partner_integration.data_mapping_version (partner_id, version, state,"
                    + " saved_at, activated_at, retired_at)"
                    + " VALUES (:p, :v, :s, :saved, :activated, :retired)")
            .param("p", id)
            .param("v", v.version())
            .param("s", v.state().name())
            .param("saved", ts(v.savedAt()))
            .param("activated", ts(v.activatedAt()))
            .param("retired", ts(v.retiredAt()))
            .update();
        writeFieldMappings(id, v);
        continue;
      }
      String before = storedState.get(v.version());
      if ("DRAFT".equals(before) && v.state() == MappingState.DRAFT) {
        jdbc.sql(
                "DELETE FROM partner_integration.field_mapping WHERE partner_id = :p AND version = :v")
            .param("p", id)
            .param("v", v.version())
            .update();
        writeFieldMappings(id, v);
        jdbc.sql(
                "UPDATE partner_integration.data_mapping_version SET saved_at = :saved"
                    + " WHERE partner_id = :p AND version = :v")
            .param("saved", ts(v.savedAt()))
            .param("p", id)
            .param("v", v.version())
            .update();
      } else if (!v.state().name().equals(before)) {
        jdbc.sql(
                "UPDATE partner_integration.data_mapping_version SET state = :s,"
                    + " activated_at = :activated, retired_at = :retired"
                    + " WHERE partner_id = :p AND version = :v")
            .param("s", v.state().name())
            .param("activated", ts(v.activatedAt()))
            .param("retired", ts(v.retiredAt()))
            .param("p", id)
            .param("v", v.version())
            .update();
      }
    }
  }

  private void writeFieldMappings(UUID partnerId, DataMappingVersion v) {
    for (FieldMapping m : v.fieldMappings()) {
      jdbc.sql(
              "INSERT INTO partner_integration.field_mapping (partner_id, version, standard_field,"
                  + " partner_field, transform) VALUES (:p, :v, :f, :pf, CAST(:t AS jsonb))")
          .param("p", partnerId)
          .param("v", v.version())
          .param("f", m.standardField().name())
          .param("pf", m.partnerField())
          .param("t", writeTransform(m.transform()))
          .update();
    }
  }

  private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec spec, PartnerJobSite p) {
    return spec.param("id", p.id().value())
        .param("name", p.organizationName().value())
        .param("website", p.website().value().toString())
        .param("contactName", p.technicalContact().name())
        .param("contactEmail", p.technicalContact().email())
        .param("contactPhone", p.technicalContact().phone())
        .param("user", p.contactUserAccountId().value())
        .param("mol", p.isMoLRecommended())
        .param("status", p.status().name())
        .param("reason", p.suspensionReason())
        .param("registeredAt", ts(p.registeredAt()))
        .param("approvedAt", ts(p.approvedAt()));
  }

  // ------------------------------------------------------------------ transform json

  private static String writeTransform(FieldTransform t) {
    if (t == null) {
      return null;
    }
    ObjectNode node = JSON.createObjectNode();
    switch (t) {
      case FieldTransform.DateFormat d -> {
        node.put("type", "DATE_FORMAT");
        node.put("pattern", d.pattern());
      }
      case FieldTransform.EnumLookup e -> {
        node.put("type", "ENUM_LOOKUP");
        ObjectNode table = node.putObject("table");
        e.table().forEach(table::put);
      }
      case FieldTransform.SplitList s -> {
        node.put("type", "SPLIT_LIST");
        node.put("separator", s.separator());
      }
    }
    try {
      return JSON.writeValueAsString(node);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("cannot write the transform", ex);
    }
  }

  private static FieldTransform readTransform(String json) {
    if (json == null) {
      return null;
    }
    try {
      JsonNode node = JSON.readTree(json);
      return switch (node.path("type").asText()) {
        case "DATE_FORMAT" -> new FieldTransform.DateFormat(node.path("pattern").asText());
        case "SPLIT_LIST" -> new FieldTransform.SplitList(node.path("separator").asText());
        case "ENUM_LOOKUP" -> {
          Map<String, String> table = new LinkedHashMap<>();
          Iterator<Map.Entry<String, JsonNode>> it = node.path("table").fields();
          while (it.hasNext()) {
            Map.Entry<String, JsonNode> e = it.next();
            table.put(e.getKey(), e.getValue().asText());
          }
          yield new FieldTransform.EnumLookup(table);
        }
        default -> throw new IllegalStateException("unknown transform type");
      };
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("cannot read the transform", ex);
    }
  }

  private static Timestamp ts(Instant i) {
    return i == null ? null : Timestamp.from(i);
  }

  private static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }
}
