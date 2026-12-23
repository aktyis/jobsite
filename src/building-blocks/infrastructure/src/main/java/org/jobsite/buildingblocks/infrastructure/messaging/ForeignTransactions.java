package org.jobsite.buildingblocks.infrastructure.messaging;

import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Review S6: the buses open the transaction of a top-level call; they never join a foreign one. */
final class ForeignTransactions {

  private ForeignTransactions() {}

  static void reject(Object message) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException(
          "bus called inside a transaction it did not open ("
              + message.getClass().getName()
              + "); do not wrap bus calls in @Transactional");
    }
  }
}
