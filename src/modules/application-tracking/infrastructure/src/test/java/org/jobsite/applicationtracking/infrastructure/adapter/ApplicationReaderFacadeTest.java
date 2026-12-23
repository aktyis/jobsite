package org.jobsite.applicationtracking.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.application.query.FindApplicationSummary;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.Test;

class ApplicationReaderFacadeTest {

  private final QueryBus bus = mock(QueryBus.class);
  private final ApplicationReaderFacade facade = new ApplicationReaderFacade(bus);
  private final UUID id = UUID.randomUUID();

  @Test
  void theSummaryIsReturned() {
    ApplicationSummaryView view =
        new ApplicationSummaryView(
            id,
            new JobSeekerId(UUID.randomUUID()),
            new JobPostingId(UUID.randomUUID()),
            new EmployerId(UUID.randomUUID()),
            "SUBMITTED",
            Instant.now(),
            Instant.now());
    when(bus.ask(new FindApplicationSummary(id))).thenReturn(Result.success(Optional.of(view)));

    assertThat(facade.findById(id)).contains(view);
  }

  @Test
  void anUnknownIdIsEmpty() {
    when(bus.ask(new FindApplicationSummary(id))).thenReturn(Result.success(Optional.empty()));

    assertThat(facade.findById(id)).isEmpty();
  }

  @Test
  void aFailedQueryIsAnIllegalStateException() {
    when(bus.ask(new FindApplicationSummary(id)))
        .thenReturn(Result.failure(Error.unavailable("QUERY_FAILED", "down")));

    assertThatThrownBy(() -> facade.findById(id)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aNullIdIsRejected() {
    assertThatThrownBy(() -> facade.findById(null)).isInstanceOf(NullPointerException.class);
  }
}
