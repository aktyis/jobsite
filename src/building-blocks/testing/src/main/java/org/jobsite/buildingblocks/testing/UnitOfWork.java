package org.jobsite.buildingblocks.testing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;

/**
 * The in-memory counterpart of the bus transactions (Foundations §5.9): {@link InMemoryBus} opens a
 * frame per send/ask on the current thread; {@link RecordingEventPublisher} registers how to undo
 * each recorded event in the innermost frame, and the bus runs the undo actions when the send
 * fails. Nested cross-module sends get their own frame, so their events survive an outer failure
 * (K-47).
 */
final class UnitOfWork {

  enum Kind {
    COMMAND,
    QUERY,
    EVENT
  }

  /** One send or ask on the current thread. */
  static final class Frame {
    final ModuleId module;
    final Kind kind;
    final MessageContext context;
    private final List<Runnable> undo = new ArrayList<>();

    private Frame(ModuleId module, Kind kind, MessageContext context) {
      this.module = module;
      this.kind = kind;
      this.context = context;
    }

    void onRollback(Runnable action) {
      undo.add(action);
    }

    void rollback() {
      for (int i = undo.size() - 1; i >= 0; i--) {
        undo.get(i).run();
      }
      undo.clear();
    }
  }

  private static final ThreadLocal<Deque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

  private UnitOfWork() {}

  /** The innermost frame, or {@code null} outside any send/ask. */
  static Frame current() {
    return FRAMES.get().peek();
  }

  static Frame push(ModuleId module, Kind kind, MessageContext context) {
    Frame frame = new Frame(module, kind, context);
    FRAMES.get().push(frame);
    return frame;
  }

  static void pop(Frame frame) {
    Deque<Frame> frames = FRAMES.get();
    if (frames.peek() != frame) {
      throw new IllegalStateException("unbalanced in-memory unit of work");
    }
    frames.pop();
    if (frames.isEmpty()) {
      FRAMES.remove();
    }
  }
}
