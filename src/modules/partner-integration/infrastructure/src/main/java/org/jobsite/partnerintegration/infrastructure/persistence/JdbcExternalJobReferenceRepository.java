package org.jobsite.partnerintegration.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.ExternalJobRef;
import org.jobsite.partnerintegration.domain.repository.ExternalJobReferenceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@link ExternalJobReferenceRepository} on plain JDBC. */
public final class JdbcExternalJobReferenceRepository implements ExternalJobReferenceRepository {

  private final JdbcClient jdbc;

  public JdbcExternalJobReferenceRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<String> findHash(PartnerId partnerId, ExternalJobRef ref) {
    return jdbc.sql(
            "SELECT trim(last_payload_hash) FROM partner_integration.external_job_reference"
                + " WHERE partner_id = :p AND external_job_ref = :r")
        .param("p", partnerId.value())
        .param("r", ref.value())
        .query(String.class)
        .optional();
  }

  @Override
  public void upsert(PartnerId partnerId, ExternalJobRef ref, String payloadHash, Instant at) {
    jdbc.sql(
            "INSERT INTO partner_integration.external_job_reference (partner_id, external_job_ref,"
                + " last_payload_hash, first_imported_at, last_imported_at)"
                + " VALUES (:p, :r, :h, :at, :at)"
                + " ON CONFLICT (partner_id, external_job_ref) DO UPDATE SET"
                + " last_payload_hash = EXCLUDED.last_payload_hash,"
                + " last_imported_at = EXCLUDED.last_imported_at")
        .param("p", partnerId.value())
        .param("r", ref.value())
        .param("h", payloadHash)
        .param("at", Timestamp.from(at))
        .update();
  }
}
