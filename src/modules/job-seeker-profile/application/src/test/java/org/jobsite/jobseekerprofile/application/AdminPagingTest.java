package org.jobsite.jobseekerprofile.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.application.command.InMemorySeekers;
import org.jobsite.jobseekerprofile.application.query.SearchJobSeekerAccountsHandler;
import org.jobsite.jobseekerprofile.application.query.SearchJobSeekerAccountsQuery;
import org.junit.jupiter.api.Test;

/** T5: CX-05 paging precondition {@code page >= 0, 1 <= size <= 100}. */
class AdminPagingTest {

  @Test
  void readerAcceptsSize100AndRejects101() {
    List<Query<?>> asked = new ArrayList<>();
    QueryBus bus =
        new QueryBus() {
          @Override
          @SuppressWarnings("unchecked")
          public <R> Result<R> ask(Query<R> query) {
            asked.add(query);
            return (Result<R>) Result.success(new Page<>(List.of(), 0, 100, 0));
          }
        };
    JobSeekerAdminReaderService reader = new JobSeekerAdminReaderService(bus);

    assertThat(reader.search(null, 0, 100).size()).isEqualTo(100);
    assertThat(reader.search("ACTIVE", 0, 1)).isNotNull();
    assertThatThrownBy(() -> reader.search(null, 0, 101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> reader.search(null, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> reader.search(null, -1, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(asked).hasSize(2);
  }

  @Test
  void searchHandlerRejectsInvalidPaging() {
    SearchJobSeekerAccountsHandler handler =
        new SearchJobSeekerAccountsHandler(new InMemorySeekers());
    for (int[] paging : new int[][] {{-1, 10}, {0, 0}, {0, 101}}) {
      var r = handler.handle(new SearchJobSeekerAccountsQuery(null, paging[0], paging[1]));
      assertThat(r).isNotNull();
      assertThat(r.error().code()).isEqualTo("COMMON_VALIDATION_FAILED");
    }
    assertThat(handler.handle(new SearchJobSeekerAccountsQuery(null, 0, 100)).isSuccess()).isTrue();
  }
}
