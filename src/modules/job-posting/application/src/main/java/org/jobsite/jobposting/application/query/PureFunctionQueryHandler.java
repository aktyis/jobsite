package org.jobsite.jobposting.application.query;

import java.util.function.Function;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.domain.Result;

/** A query handler that touches no store and so runs without a transaction. */
final class PureFunctionQueryHandler<Q extends Query<R>, R>
    implements NonTransactionalQueryHandler<Q, R> {

  private final Class<Q> type;
  private final Function<Q, Result<R>> function;

  PureFunctionQueryHandler(Class<Q> type, Function<Q, Result<R>> function) {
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
