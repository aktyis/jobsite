package org.jobsite.identityaccess.infrastructure.persistence;

import java.util.function.Supplier;
import org.jobsite.identityaccess.application.command.support.IndependentUnit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Production {@link IndependentUnit}: a {@code REQUIRES_NEW} transaction on the same thread, so
 * failure-path writes (attempt counters, lockout, access log rows) commit although the command's
 * own transaction rolls back (package §14.1 step 2).
 */
public class TransactionalIndependentUnit implements IndependentUnit {

  private final TransactionTemplate requiresNew;

  public TransactionalIndependentUnit(PlatformTransactionManager transactions) {
    this.requiresNew = new TransactionTemplate(transactions);
    this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public <T> T run(Supplier<T> work) {
    return requiresNew.execute(status -> work.get());
  }
}
