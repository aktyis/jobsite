package org.jobsite.partnerintegration.application.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.application.command.ClaimImportRunCommand;
import org.jobsite.partnerintegration.application.command.CompleteImportRunCommand;
import org.jobsite.partnerintegration.application.command.FailImportRunCommand;
import org.jobsite.partnerintegration.application.command.ImportPartnerJobCommand;
import org.jobsite.partnerintegration.application.command.RecordImportRowErrorCommand;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.RowError;
import org.jobsite.partnerintegration.domain.model.RowOutcome;
import org.jobsite.partnerintegration.domain.port.FeedUnreadableException;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.port.UploadedFile;

/**
 * Processes one claimed import run (package §14.1, SAGA PartnerJobIngest step 2). Each step is a
 * system command with its own transaction; a row that throws or fails never stops the run
 * (Q-BC08-P10). Logs carry IDs and row numbers only, never an exception message or a raw value
 * (plan rule 8).
 */
public final class ImportRunWorker {

  private static final System.Logger LOG = System.getLogger(ImportRunWorker.class.getName());

  private static final String ROW_FAILED_MESSAGE = "the row could not be processed";

  private final CommandBus commands;
  private final PartnerJobFeed feed;
  private final IdGenerator ids;

  public ImportRunWorker(CommandBus commands, PartnerJobFeed feed, IdGenerator ids) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.feed = Objects.requireNonNull(feed, "feed");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** Claims and processes at most one run; {@code false} if nothing was claimed. */
  public boolean processNext() {
    Result<Optional<ClaimedImportRun>> claim = send(new ClaimImportRunCommand());
    if (claim.isFailure() || claim.value().isEmpty()) {
      return false;
    }
    ClaimedImportRun run = claim.value().get();
    try {
      process(run);
    } catch (RuntimeException e) {
      // never leave the run RUNNING (it would be reclaimed forever); no exception text is logged
      LOG.log(System.Logger.Level.ERROR, "partner import run failed runId=" + run.id());
      send(new FailImportRunCommand(run.id()));
    }
    return true;
  }

  private void process(ClaimedImportRun run) {
    if (run.content() == null) {
      send(new FailImportRunCommand(run.id()));
      return;
    }
    List<RawPartnerJob> rows;
    try (Stream<RawPartnerJob> stream =
        feed.read(new UploadedFile(run.fileName(), "text/csv", run.content()))) {
      rows = new ArrayList<>(stream.toList());
    } catch (FeedUnreadableException e) {
      send(new FailImportRunCommand(run.id()));
      return;
    }
    int accepted = 0;
    int rejected = 0;
    int unchanged = 0;
    for (RawPartnerJob row : rows) {
      RowOutcome outcome = importRow(run, row);
      switch (outcome) {
        case RowOutcome.Accepted a -> accepted++;
        case RowOutcome.Unchanged u -> unchanged++;
        case RowOutcome.Rejected r -> {
          rejected++;
          send(
              new RecordImportRowErrorCommand(
                  run.id(), new RowError(row.rowNumber(), r.code(), r.field(), r.message())));
        }
      }
    }
    send(new CompleteImportRunCommand(run.id(), rows.size(), accepted, rejected, unchanged));
  }

  private RowOutcome importRow(ClaimedImportRun run, RawPartnerJob row) {
    try {
      Result<RowOutcome> r =
          send(
              new ImportPartnerJobCommand(
                  run.partnerId(), run.id(), row, run.ignoreUnchangedHash()));
      if (r.isSuccess()) {
        return r.value();
      }
    } catch (RuntimeException e) {
      // falls through: logged below without the exception text
    }
    LOG.log(
        System.Logger.Level.ERROR,
        "partner import row failed runId=" + run.id() + " rowNumber=" + row.rowNumber());
    return new RowOutcome.Rejected(PartnerIntegrationErrors.ROW_FAILED, null, ROW_FAILED_MESSAGE);
  }

  private <R> Result<R> send(org.jobsite.buildingblocks.application.Command<R> command) {
    UUID correlation = ids.newUuid();
    return commands.send(command, MessageContext.system(correlation, null));
  }
}
