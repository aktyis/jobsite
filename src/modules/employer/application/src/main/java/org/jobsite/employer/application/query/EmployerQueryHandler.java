package org.jobsite.employer.application.query;

import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** A read-only BC-05 query answered by one function of {@link EmployerQueries}. */
public final class EmployerQueryHandler<Q extends Query<R>, R> implements QueryHandler<Q, R> {

  private final Class<Q> type;
  private final Function<Q, Result<R>> answer;

  public EmployerQueryHandler(Class<Q> type, Function<Q, Result<R>> answer) {
    this.type = Objects.requireNonNull(type, "type");
    this.answer = Objects.requireNonNull(answer, "answer");
  }

  @Override
  public Class<Q> queryType() {
    return type;
  }

  @Override
  public Result<R> handle(Q query) {
    return answer.apply(query);
  }
}
