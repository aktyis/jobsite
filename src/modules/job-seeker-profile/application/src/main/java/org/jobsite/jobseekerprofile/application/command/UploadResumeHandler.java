package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import java.util.Locale;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.model.ResumeFileType;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/** Handles {@link UploadResumeCommand}. */
public final class UploadResumeHandler implements CommandHandler<UploadResumeCommand, ResumeId> {

  private final Seekers seekers;
  private final DocumentStore documents;
  private final EventPublisher events;
  private final Clock clock;
  private final IdGenerator ids;

  public UploadResumeHandler(
      Seekers seekers,
      DocumentStore documents,
      EventPublisher events,
      Clock clock,
      IdGenerator ids) {
    this.seekers = seekers;
    this.documents = documents;
    this.events = events;
    this.clock = clock;
    this.ids = ids;
  }

  @Override
  public Class<UploadResumeCommand> commandType() {
    return UploadResumeCommand.class;
  }

  @Override
  public Result<ResumeId> handle(UploadResumeCommand c) {
    return seekers.change(
        c.jobSeekerId(),
        s -> {
          Result<Void> state = s.checkCanUpload();
          if (state.isFailure()) {
            return Result.failure(state.error());
          }
          UploadRules rules = documents.uploadRules(SeekerDocumentPurpose.CV);
          ResumeFileType type = fileType(c.contentType());
          if (!rules.allows(c.contentType()) || type == null) {
            return Result.failure(JobSeekerProfileErrors.unsupportedFileType());
          }
          if (!rules.fits(c.sizeBytes())) {
            return Result.failure(JobSeekerProfileErrors.fileTooLarge());
          }
          Result<DocumentId> stored =
              documents.store(
                  c.jobSeekerId(),
                  SeekerDocumentPurpose.CV,
                  c.fileName(),
                  c.contentType(),
                  c.content(),
                  c.sizeBytes());
          if (stored.isFailure()) {
            return Result.failure(stored.error());
          }
          ResumeId id = ResumeId.newId(ids);
          Result<Void> replaced =
              s.replaceResume(new Resume(id, stored.value(), type, clock.instant(), true));
          if (replaced.isFailure()) {
            return Result.failure(replaced.error());
          }
          events.publish(
              new ResumeUploaded(c.jobSeekerId(), id.value(), stored.value(), type.name()));
          return Result.success(id);
        });
  }

  /** PDF, DOCX or TXT from the content type; {@code null} for anything else. */
  static ResumeFileType fileType(String contentType) {
    if (contentType == null) {
      return null;
    }
    String base = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    return switch (base) {
      case "application/pdf" -> ResumeFileType.PDF;
      case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
          ResumeFileType.DOCX;
      case "text/plain" -> ResumeFileType.TXT;
      default -> null;
    };
  }
}
