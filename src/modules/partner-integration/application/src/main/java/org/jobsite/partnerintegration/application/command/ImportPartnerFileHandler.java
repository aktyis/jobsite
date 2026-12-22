package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.policy.ImportFileLimits;
import org.jobsite.partnerintegration.domain.port.FeedUnreadableException;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.port.UploadedFile;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/**
 * {@code ImportPartnerFileService} (package §7), checks in the order of Q-BC08-P13: NOT_FOUND,
 * NOT_PARTNER_USER, the ADMIN-only {@code ignoreUnchangedHash}, partner APPROVED, ACTIVE mapping,
 * size, readable file, row count. A refused request creates no run. No event.
 */
public final class ImportPartnerFileHandler
    implements CommandHandler<ImportPartnerFileCommand, ImportRunSummary> {

  private final PartnerJobSiteRepository partners;
  private final ImportRunRepository runs;
  private final PartnerJobFeed feed;
  private final ImportFileLimits limits;
  private final Clock clock;
  private final IdGenerator ids;

  public ImportPartnerFileHandler(
      PartnerJobSiteRepository partners,
      ImportRunRepository runs,
      PartnerJobFeed feed,
      ImportFileLimits limits,
      Clock clock,
      IdGenerator ids) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.feed = Objects.requireNonNull(feed, "feed");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<ImportPartnerFileCommand> commandType() {
    return ImportPartnerFileCommand.class;
  }

  @Override
  public Result<ImportRunSummary> handle(ImportPartnerFileCommand c) {
    Result<PartnerJobSite> loaded = PartnerAccess.loadFor(partners, c.partnerId(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    if (c.ignoreUnchangedHash() && !c.actor().hasRole(Role.ADMIN)) {
      return Result.failure(PartnerIntegrationErrors.commonForbidden());
    }
    Result<DataMappingVersion> importable = loaded.value().importableMapping();
    if (importable.isFailure()) {
      return Result.failure(importable.error());
    }
    UploadedFile file = c.file();
    if (limits.tooManyBytes(file.content().length)) {
      return Result.failure(
          PartnerIntegrationErrors.fileTooLarge("more than " + limits.maxBytes() + " bytes"));
    }
    long rows;
    try (Stream<RawPartnerJob> stream = feed.read(file)) {
      rows = stream.limit(limits.maxRows() + 1L).count();
    } catch (FeedUnreadableException e) {
      return Result.failure(PartnerIntegrationErrors.fileUnreadable(e.getMessage()));
    }
    if (limits.tooManyRows(rows)) {
      return Result.failure(
          PartnerIntegrationErrors.fileTooLarge("more than " + limits.maxRows() + " rows"));
    }
    UUID runId = ids.newUuid();
    runs.create(
        ImportRun.queued(
            runId,
            c.partnerId(),
            c.actor().userAccountId(),
            file.fileName(),
            c.ignoreUnchangedHash(),
            (int) rows,
            clock.instant()),
        file.content());
    return Result.success(
        new ImportRunSummary(runId, "QUEUED", c.ignoreUnchangedHash(), (int) rows, 0, 0, 0));
  }
}
