package org.jobsite.archfixture.kernel.application;

import org.jobsite.archfixture.kernel.domain.Result;

public interface QueryHandler<Q extends Query<R>, R> {
  Result<R> handle(Q query);
}
