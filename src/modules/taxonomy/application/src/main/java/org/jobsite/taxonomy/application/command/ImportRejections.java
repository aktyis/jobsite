package org.jobsite.taxonomy.application.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jobsite.taxonomy.application.query.ImportRowError;

/**
 * Hands the row errors of a rejected import from {@link ImportTaxonomyCsvHandler} to its caller
 * without a second parse (code review S5, Q-BC02-T01). The kernel {@code Error} has no room for
 * them and the command signature is fixed by the package, so the handler reports them to a
 * collector bound to the calling thread for the duration of {@link #capture}. The in-process
 * command bus runs the handler on the caller's thread.
 */
public final class ImportRejections {

  private static final ThreadLocal<List<ImportRowError>> SINK = new ThreadLocal<>();

  private ImportRejections() {}

  /** The result of the call plus the row errors the import handler reported during it. */
  public record Outcome<T>(T result, List<ImportRowError> rowErrors) {
    public Outcome {
      rowErrors = List.copyOf(rowErrors);
    }
  }

  /** Runs {@code call} and collects the row errors reported while it runs. */
  public static <T> Outcome<T> capture(Supplier<T> call) {
    List<ImportRowError> previous = SINK.get();
    List<ImportRowError> sink = new ArrayList<>();
    SINK.set(sink);
    try {
      T result = call.get();
      return new Outcome<>(result, sink);
    } finally {
      if (previous == null) {
        SINK.remove();
      } else {
        SINK.set(previous);
      }
    }
  }

  /** Reports row errors to the current {@link #capture}, if any. */
  static void report(List<ImportRowError> errors) {
    List<ImportRowError> sink = SINK.get();
    if (sink != null) {
      sink.addAll(errors);
    }
  }
}
