package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;

/**
 * What the current thread is handling: a stack of frames, one per command send, query ask or event
 * handling (Foundations §5.5). The buses push frames; the outbox publisher checks the innermost
 * frame (K-42, K-43); nested calls read it (K-47); the message context comes from it (K-44). One
 * instance per application context.
 */
public final class ExecutionScope {

  /** What a frame handles. */
  public enum Kind {
    COMMAND,
    QUERY,
    EVENT
  }

  /**
   * One message being handled.
   *
   * @param module module owning the handler
   * @param kind command, query or event
   * @param context correlation, causation and actor
   */
  public record Frame(ModuleId module, Kind kind, MessageContext context) {

    /** Requires all parts. */
    public Frame {
      Objects.requireNonNull(module, "module");
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(context, "context");
    }
  }

  private final ThreadLocal<Deque<Frame>> frames = ThreadLocal.withInitial(ArrayDeque::new);

  /** The innermost frame of the current thread, or {@code null}. */
  public Frame current() {
    return frames.get().peek();
  }

  /** Runs {@code body} inside {@code frame}. */
  public <T> T call(Frame frame, Supplier<T> body) {
    Deque<Frame> stack = frames.get();
    stack.push(Objects.requireNonNull(frame, "frame"));
    try {
      return body.get();
    } finally {
      stack.pop();
      if (stack.isEmpty()) {
        frames.remove();
      }
    }
  }
}
