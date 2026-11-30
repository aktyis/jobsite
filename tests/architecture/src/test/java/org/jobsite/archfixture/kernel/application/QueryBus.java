package org.jobsite.archfixture.kernel.application;

import org.jobsite.archfixture.kernel.domain.Result;

public interface QueryBus {
  <R> Result<R> ask(Query<R> query);
}
