package org.jobsite.jobseekerprofile.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.jobseekerprofile.api.dto.AccountDeletionAdminResponse;
import org.jobsite.jobseekerprofile.api.dto.PageResponse;
import org.jobsite.jobseekerprofile.application.query.AccountDeletionAdminDto;
import org.jobsite.jobseekerprofile.application.query.ListAccountDeletionsQuery;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin dashboard of open AccountDeletion processes (SAGA-AD-4); MFA by the kernel filter. */
@RestController
@RequestMapping("/api/v1/admin/account-deletions")
public class AdminAccountDeletionController {

  private final QueryBus queries;
  private final CurrentUser currentUser;

  public AdminAccountDeletionController(QueryBus queries, CurrentUser currentUser) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  public PageResponse<AccountDeletionAdminResponse> list(
      @RequestParam(required = false) AccountDeletionState state,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Page<AccountDeletionAdminDto> result =
        Outcomes.value(
            queries.ask(new ListAccountDeletionsQuery(state, page, size, currentUser.actor())));
    return new PageResponse<>(
        result.items().stream().map(AdminAccountDeletionController::row).toList(),
        result.page(),
        result.size(),
        result.totalItems());
  }

  private static AccountDeletionAdminResponse row(AccountDeletionAdminDto d) {
    return new AccountDeletionAdminResponse(
        d.jobSeekerId().value(),
        d.state().name(),
        d.requestedAt(),
        d.deadlineAt(),
        d.legalDeadlineAt(),
        d.acknowledgedContexts().stream().map(Enum::name).sorted().toList(),
        d.missingContexts().stream().map(Enum::name).sorted().toList(),
        d.retryCount(),
        d.lastRetryAt(),
        d.escalatedAt());
  }
}
