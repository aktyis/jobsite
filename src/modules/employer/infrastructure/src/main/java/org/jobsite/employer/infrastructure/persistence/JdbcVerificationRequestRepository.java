package org.jobsite.employer.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.DecisionType;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationDecision;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link VerificationRequestRepository} on plain JDBC. The claim leases requests with {@code FOR
 * UPDATE SKIP LOCKED} (Q-BC05-P03); leaving {@code AUTO_CHECK_PENDING} clears the lease.
 */
public final class JdbcVerificationRequestRepository implements VerificationRequestRepository {

  private static final String COLUMNS =
      "id, employer_id, state, check_registration_number, check_vat_number, check_mobile,"
          + " checked_at, opened_at, closed_at, version";
  private static final String OPEN = "('AUTO_CHECK_PENDING', 'MANUAL_REVIEW', 'CONTACTED')";

  /** The open request is always the latest (INV-07); then by time, closed last. */
  private static final String LATEST =
      "(state IN " + OPEN + ") DESC, opened_at DESC, closed_at DESC NULLS FIRST, id DESC";

  private final JdbcClient jdbc;

  public JdbcVerificationRequestRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<VerificationRequest> findById(VerificationRequestId id) {
    return one("WHERE id = :p", id.value());
  }

  @Override
  public Optional<VerificationRequest> findOpenByEmployer(EmployerId employerId) {
    return one("WHERE employer_id = :p AND state IN " + OPEN, employerId.value());
  }

  @Override
  public Optional<VerificationRequest> findLatestByEmployer(EmployerId employerId) {
    return one("WHERE employer_id = :p ORDER BY " + LATEST + " LIMIT 1", employerId.value());
  }

  private Optional<VerificationRequest> one(String where, UUID param) {
    return jdbc
        .sql("SELECT " + COLUMNS + " FROM employer.verification_request " + where)
        .param("p", param)
        .query((rs, n) -> row(rs))
        .list()
        .stream()
        .findFirst();
  }

  @Override
  public Result<Void> add(VerificationRequest request) {
    try {
      int inserted =
          jdbc.sql(
                  "INSERT INTO employer.verification_request ("
                      + COLUMNS
                      + ") VALUES (:id, :employerId, :state, :reg, :vat, :mobile, :checkedAt,"
                      + " :openedAt, :closedAt, 0)"
                      + " ON CONFLICT (employer_id)"
                      + " WHERE state IN ('AUTO_CHECK_PENDING', 'MANUAL_REVIEW', 'CONTACTED')"
                      + " DO NOTHING")
              .param("id", request.id().value())
              .param("employerId", request.employerId().value())
              .param("state", request.state().name())
              .param("reg", outcome(request.autoCheckResult(), 0))
              .param("vat", outcome(request.autoCheckResult(), 1))
              .param("mobile", outcome(request.autoCheckResult(), 2))
              .param("checkedAt", checkedAt(request))
              .param("openedAt", Timestamp.from(request.openedAt()))
              .param("closedAt", timestamp(request.closedAt()))
              .update();
      if (inserted == 0) {
        // INV-07 without a failed statement: the inbox transaction stays usable (review S-1).
        return Result.failure(EmployerErrors.verificationOpenExists());
      }
      insertDecisions(request, 0);
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  @Override
  public Result<Void> save(VerificationRequest request) {
    try {
      int updated =
          jdbc.sql(
                  "UPDATE employer.verification_request SET state = :state,"
                      + " check_registration_number = :reg, check_vat_number = :vat,"
                      + " check_mobile = :mobile, checked_at = :checkedAt, closed_at = :closedAt,"
                      + " claimed_until = CASE WHEN :state = 'AUTO_CHECK_PENDING'"
                      + " THEN claimed_until ELSE NULL END,"
                      + " version = version + 1 WHERE id = :id AND version = :version")
              .param("id", request.id().value())
              .param("state", request.state().name())
              .param("reg", outcome(request.autoCheckResult(), 0))
              .param("vat", outcome(request.autoCheckResult(), 1))
              .param("mobile", outcome(request.autoCheckResult(), 2))
              .param("checkedAt", checkedAt(request))
              .param("closedAt", timestamp(request.closedAt()))
              .param("version", request.version())
              .update();
      if (updated == 0) {
        throw new OptimisticLockingFailureException(
            "VerificationRequest " + request.id().value().toString() + " was changed concurrently");
      }
      int stored =
          jdbc.sql(
                  "SELECT count(*) FROM employer.verification_decision"
                      + " WHERE verification_request_id = :r")
              .param("r", request.id().value())
              .query(Integer.class)
              .single();
      insertDecisions(request, stored);
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  @Override
  public List<VerificationRequest> claimAutoCheckBatch(int limit, Instant now, Duration lease) {
    return jdbc.sql(
            "UPDATE employer.verification_request SET claimed_until = :until WHERE id IN ("
                + " SELECT id FROM employer.verification_request"
                + " WHERE state = 'AUTO_CHECK_PENDING'"
                + " AND (claimed_until IS NULL OR claimed_until < :now)"
                + " ORDER BY opened_at LIMIT :limit FOR UPDATE SKIP LOCKED) RETURNING "
                + COLUMNS)
        .param("until", Timestamp.from(now.plus(lease)))
        .param("now", Timestamp.from(now))
        .param("limit", limit)
        .query((rs, n) -> row(rs))
        .list();
  }

  @Override
  public List<EmployerId> findMisalignedEmployerIds(int limit) {
    return jdbc.sql(
            "SELECT e.id FROM employer.employer e JOIN ("
                + " SELECT DISTINCT ON (employer_id) employer_id, id, state"
                + " FROM employer.verification_request ORDER BY employer_id, "
                + LATEST
                + ") r ON r.employer_id = e.id"
                + " WHERE e.status = 'ACTIVE' AND ("
                + " (r.state IN "
                + OPEN
                + " AND e.verification_status NOT IN ('PENDING', 'VERIFIED'))"
                + " OR (r.state IN ('VERIFIED', 'REJECTED')"
                + " AND (e.last_applied_verification_request_id IS DISTINCT FROM r.id"
                + " OR e.verification_status = 'PENDING')))"
                + " ORDER BY e.id LIMIT :limit")
        .param("limit", limit)
        .query((rs, n) -> new EmployerId(rs.getObject(1, UUID.class)))
        .list();
  }

  private void insertDecisions(VerificationRequest request, int from) {
    List<VerificationDecision> decisions = request.decisions();
    for (int i = from; i < decisions.size(); i++) {
      VerificationDecision d = decisions.get(i);
      jdbc.sql(
              "INSERT INTO employer.verification_decision (id, verification_request_id, position,"
                  + " officer_id, decision, reason, at)"
                  + " VALUES (gen_random_uuid(), :r, :p, :o, :d, :reason, :at)")
          .param("r", request.id().value())
          .param("p", i)
          .param("o", d.officerId().value())
          .param("d", d.decision().name())
          .param("reason", d.reason())
          .param("at", Timestamp.from(d.at()))
          .update();
    }
  }

  private VerificationRequest row(ResultSet rs) throws SQLException {
    UUID id = rs.getObject("id", UUID.class);
    String reg = rs.getString("check_registration_number");
    RegistryCheckResult result =
        reg == null
            ? null
            : new RegistryCheckResult(
                CheckOutcome.valueOf(reg),
                CheckOutcome.valueOf(rs.getString("check_vat_number")),
                CheckOutcome.valueOf(rs.getString("check_mobile")),
                rs.getTimestamp("checked_at").toInstant());
    List<VerificationDecision> decisions =
        jdbc.sql(
                "SELECT officer_id, decision, reason, at FROM employer.verification_decision"
                    + " WHERE verification_request_id = :r ORDER BY position")
            .param("r", id)
            .query((d, n) ->
                new VerificationDecision(
                    new UserAccountId(d.getObject(1, UUID.class)),
                    DecisionType.valueOf(d.getString(2)),
                    d.getString(3),
                    d.getTimestamp(4).toInstant()))
            .list();
    Timestamp closed = rs.getTimestamp("closed_at");
    return VerificationRequest.rehydrate(
        new VerificationRequestId(id),
        rs.getLong("version"),
        new EmployerId(rs.getObject("employer_id", UUID.class)),
        VerificationState.valueOf(rs.getString("state")),
        result,
        decisions,
        rs.getTimestamp("opened_at").toInstant(),
        closed == null ? null : closed.toInstant());
  }

  private static String outcome(RegistryCheckResult r, int which) {
    if (r == null) {
      return null;
    }
    return switch (which) {
      case 0 -> r.registrationNumber().name();
      case 1 -> r.vatNumber().name();
      default -> r.mobile().name();
    };
  }

  private static Timestamp checkedAt(VerificationRequest r) {
    return r.autoCheckResult() == null ? null : Timestamp.from(r.autoCheckResult().checkedAt());
  }

  private static Timestamp timestamp(Instant i) {
    return i == null ? null : Timestamp.from(i);
  }
}
