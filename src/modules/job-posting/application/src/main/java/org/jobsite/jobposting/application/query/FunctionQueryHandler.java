package org.jobsite.jobposting.application.query;

import java.util.function.Function;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** A read-only query handler over a function of the query. */
final class FunctionQueryHandler<Q extends Query<R>, R> implements QueryHandler<Q, R> {

  private final Class<Q> type;
  private final Function<Q, Result<R>> function;

  FunctionQueryHandler(Class<Q> type, Function<Q, Result<R>> function) {
    this.type = type;
    this.function = function;
  }

  @Override
  public Class<Q> queryType() {
    return type;
  }

  @Override
  public Result<R> handle(Q query) {
    return function.apply(query);
  }
}
