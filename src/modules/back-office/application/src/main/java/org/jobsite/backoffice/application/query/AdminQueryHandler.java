package org.jobsite.backoffice.application.query;

import java.util.function.Function;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** The handler of one query type; the function is the only thing that differs. */
public final class AdminQueryHandler<Q extends Query<R>, R> implements QueryHandler<Q, R> {

  private final Class<Q> type;
  private final Function<Q, Result<R>> body;

  public AdminQueryHandler(Class<Q> type, Function<Q, Result<R>> body) {
    this.type = type;
    this.body = body;
  }

  @Override
  public Class<Q> queryType() {
    return type;
  }

  @Override
  public Result<R> handle(Q query) {
    return body.apply(query);
  }
}
