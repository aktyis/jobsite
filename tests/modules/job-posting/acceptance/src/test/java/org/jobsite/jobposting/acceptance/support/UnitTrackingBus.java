package org.jobsite.jobposting.acceptance.support;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.InMemoryBus;

/**
 * The {@link CommandBus} handed to the module's workers: forwards to the {@link InMemoryBus} and
 * opens one tracked unit in {@link InMemoryJobPostingRepository} per top-level send, so a test can
 * read which postings each transaction wrote (the "repository spy" of T-BC07-A12; observable
 * state, not a Mockito verify).
 */
public final class UnitTrackingBus implements CommandBus {

  private final InMemoryBus delegate;
  private final InMemoryJobPostingRepository postings;

  public UnitTrackingBus(InMemoryBus delegate, InMemoryJobPostingRepository postings) {
    this.delegate = Objects.requireNonNull(delegate);
    this.postings = Objects.requireNonNull(postings);
  }

  @Override
  public <R> Result<R> send(Command<R> command) {
    if (delegate.insideUnit()) {
      return delegate.send(command);
    }
    postings.beginUnit(command.getClass().getSimpleName());
    try {
      return delegate.send(command);
    } finally {
      postings.endUnit();
    }
  }

  @Override
  public <R> Result<R> send(Command<R> command, MessageContext context) {
    if (delegate.insideUnit()) {
      return delegate.send(command, context);
    }
    postings.beginUnit(command.getClass().getSimpleName());
    try {
      return delegate.send(command, context);
    } finally {
      postings.endUnit();
    }
  }
}
