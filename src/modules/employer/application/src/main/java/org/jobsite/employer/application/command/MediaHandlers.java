package org.jobsite.employer.application.command;

import java.io.InputStream;
import java.time.Clock;
import java.util.Objects;
import java.util.function.BiFunction;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.service.UploadChecks;

/**
 * The common upload flow of logo, images and documents (Q-BC05-P18): BC-03 rules → store the new
 * file → change and save the aggregate (a failed save deletes the new file again, Q-BC03-PL-05) →
 * publish. File names are never logged.
 */
final class MediaHandlers {

  private static final System.Logger LOG = System.getLogger(MediaHandlers.class.getName());

  private final EmployerRepository employers;
  private final DocumentStore documents;
  private final EventPublisher events;
  private final Clock clock;

  MediaHandlers(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.documents = Objects.requireNonNull(documents, "documents");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  EmployerRepository employers() {
    return employers;
  }

  Clock clock() {
    return clock;
  }

  /** Checks, stores the file, applies {@code change} (new id → result), saves and publishes. */
  Result<DocumentId> upload(
      Employer employer,
      CompanyFilePurpose purpose,
      String fileName,
      String contentType,
      long size,
      InputStream content,
      BiFunction<Employer, DocumentId, Result<Void>> change) {
    Result<DocumentId> stored =
        UploadChecks.rules(documents, purpose)
            .flatMap(rules -> rules.check(contentType, size))
            .flatMap(
                v -> documents.store(employer.id(), purpose, fileName, contentType, content, size));
    if (stored.isFailure()) {
      return stored;
    }
    DocumentId id = stored.value();
    Result<Void> saved;
    try {
      saved = change.apply(employer, id).flatMap(v -> employers.save(employer));
    } catch (RuntimeException ex) {
      delete(employer.id(), id);
      throw ex;
    }
    if (saved.isFailure()) {
      delete(employer.id(), id);
      return Result.failure(saved.error());
    }
    DomainEvents.publish(events, employer);
    return Result.success(id);
  }

  /** Saves and publishes a change, then deletes the file that is no longer referenced. */
  Result<Void> saveThenDelete(Employer employer, DocumentId unreferenced) {
    return employers
        .save(employer)
        .onSuccess(v -> {
          DomainEvents.publish(events, employer);
          delete(employer.id(), unreferenced);
        });
  }

  void delete(EmployerId employerId, DocumentId id) {
    Result<Void> deleted = documents.delete(id);
    if (deleted.isFailure()) {
      LOG.log(
          System.Logger.Level.WARNING,
          "employer {0}: document {1} could not be deleted ({2})",
          employerId,
          id,
          deleted.error().code());
    }
  }
}
