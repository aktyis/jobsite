package org.jobsite.employer.domain.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationRequestId;

/** Verification requests; the {@code AUTO_CHECK_PENDING} ones are the worker queue. */
public interface VerificationRequestRepository {

  Optional<VerificationRequest> findById(VerificationRequestId id);

  Optional<VerificationRequest> findOpenByEmployer(EmployerId employerId);

  Optional<VerificationRequest> findLatestByEmployer(EmployerId employerId);

  /** {@code _VERIFICATION_OPEN_EXISTS} when another request of the employer is open (INV-07). */
  Result<Void> add(VerificationRequest request);

  /** Saving a request in a state other than {@code AUTO_CHECK_PENDING} drops its lease. */
  Result<Void> save(VerificationRequest request);

  /**
   * Leases up to {@code limit} {@code AUTO_CHECK_PENDING} requests whose lease is absent or
   * expired at {@code now} until {@code now + lease} (Q-BC05-P03).
   */
  List<VerificationRequest> claimAutoCheckBatch(int limit, Instant now, Duration lease);

  /** Employers whose verification status may not match their latest request (SAGA-EV-4). */
  List<EmployerId> findMisalignedEmployerIds(int limit);
}
