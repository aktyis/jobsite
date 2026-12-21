package org.jobsite.employer.application;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.ApproveVerificationCommand;
import org.jobsite.employer.application.command.BanEmployerCommand;
import org.jobsite.employer.application.command.DeactivateEmployerCommand;
import org.jobsite.employer.application.command.IssueVerificationDocumentUrlCommand;
import org.jobsite.employer.application.command.MarkContactedCommand;
import org.jobsite.employer.application.command.ReinstateEmployerCommand;
import org.jobsite.employer.application.command.RejectVerificationCommand;
import org.jobsite.employer.application.command.ReturnToManualReviewCommand;
import org.jobsite.employer.application.command.RevokeVerificationCommand;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.jobsite.employer.application.query.FindMembershipQuery;
import org.jobsite.employer.application.query.FindOpenVerificationCaseQuery;
import org.jobsite.employer.application.query.FindPublicProfileQuery;
import org.jobsite.employer.application.query.MemberUserAccountIdsQuery;
import org.jobsite.employer.application.query.SearchEmployersQuery;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;

/**
 * The {@code contracts.api} implementations of BC-05 over the module's buses (K-47). Officer
 * decisions are followed by the employer sync in its own transaction (Q-BC05-P02).
 */
public final class EmployerFacade
    implements EmployerMembershipReader,
        EmployerPublicProfileReader,
        EmployerVerificationReader,
        VerificationOfficerCommands,
        EmployerAdminCommands,
        EmployerAdminReader {

  static final int MAX_PAGE_SIZE = 100;

  private final CommandBus commands;
  private final QueryBus queries;

  EmployerFacade(CommandBus commands, QueryBus queries) {
    this.commands = commands;
    this.queries = queries;
  }

  // ------------------------------------------------------------- membership, public profile

  @Override
  public Optional<EmployerMembershipView> findByUserAccountId(UserAccountId userAccountId) {
    return ask(new FindMembershipQuery(userAccountId));
  }

  @Override
  public boolean isMember(UserAccountId userAccountId, EmployerId employerId) {
    return findByUserAccountId(userAccountId)
        .filter(m -> m.employerId().equals(employerId))
        .isPresent();
  }

  @Override
  public boolean isOwner(UserAccountId userAccountId, EmployerId employerId) {
    return findByUserAccountId(userAccountId)
        .filter(m -> m.employerId().equals(employerId) && "OWNER".equals(m.role()))
        .isPresent();
  }

  @Override
  public List<UserAccountId> memberUserAccountIds(EmployerId employerId) {
    return ask(new MemberUserAccountIdsQuery(employerId));
  }

  @Override
  public Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId) {
    return ask(new FindPublicProfileQuery(employerId));
  }

  // ------------------------------------------------------------- verification

  @Override
  public Optional<VerificationCaseView> findOpenCase(EmployerId employerId) {
    return ask(new FindOpenVerificationCaseQuery(employerId));
  }

  @Override
  public Result<URI> documentUrl(
      EmployerId employerId, DocumentId documentId, UserAccountId officerId) {
    return commands.send(
        new IssueVerificationDocumentUrlCommand(employerId, documentId, officerId));
  }

  @Override
  public Result<Void> approve(EmployerId employerId, UserAccountId officerId) {
    return thenSync(employerId, new ApproveVerificationCommand(employerId, officerId));
  }

  @Override
  public Result<Void> reject(EmployerId employerId, UserAccountId officerId, String reason) {
    return thenSync(employerId, new RejectVerificationCommand(employerId, officerId, reason));
  }

  @Override
  public Result<Void> markContacted(EmployerId employerId, UserAccountId officerId, String note) {
    return commands.send(new MarkContactedCommand(employerId, officerId, note));
  }

  @Override
  public Result<Void> returnToManualReview(EmployerId employerId, UserAccountId officerId) {
    return commands.send(new ReturnToManualReviewCommand(employerId, officerId));
  }

  private Result<Void> thenSync(EmployerId employerId, Command<Void> decision) {
    Result<Void> r = commands.send(decision);
    if (r.isSuccess()) {
      try {
        commands.send(new SyncEmployerVerificationStatusCommand(employerId));
      } catch (RuntimeException ex) {
        // repaired by the reconciler (SAGA-EV-4)
      }
    }
    return r;
  }

  // ------------------------------------------------------------- admin

  @Override
  public Result<Void> deactivate(EmployerId employerId, AdminId adminId, String reason) {
    return commands.send(new DeactivateEmployerCommand(employerId, adminId, reason));
  }

  @Override
  public Result<Void> ban(EmployerId employerId, AdminId adminId, String reason) {
    return commands.send(new BanEmployerCommand(employerId, adminId, reason));
  }

  @Override
  public Result<Void> reinstate(EmployerId employerId, AdminId adminId) {
    return commands.send(new ReinstateEmployerCommand(employerId, adminId));
  }

  @Override
  public Result<Void> revokeVerification(
      EmployerId employerId, UserAccountId actingStaff, String reason) {
    return commands.send(new RevokeVerificationCommand(employerId, actingStaff, reason));
  }

  @Override
  public Page<EmployerAccountSummary> search(String status, int page, int size) {
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("page must be >= 0 and size 1.." + MAX_PAGE_SIZE);
    }
    return ask(new SearchEmployersQuery(status, page, size));
  }

  private <R> R ask(Query<R> query) {
    Result<R> r = queries.ask(query);
    if (r.isFailure()) {
      throw new IllegalStateException("BC-05 query failed: " + r.error().code());
    }
    return r.value();
  }
}
