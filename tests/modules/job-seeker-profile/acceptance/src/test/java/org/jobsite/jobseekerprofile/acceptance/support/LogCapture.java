package org.jobsite.jobseekerprofile.acceptance.support;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import org.slf4j.LoggerFactory;

/**
 * Captures every log line written while it is open (plan S8, Q-BC03-PL-08): SLF4J/Logback (and
 * {@code System.Logger}, which {@code slf4j-jdk-platform-logging} routes to SLF4J) at TRACE, plus
 * {@code java.util.logging}. Each captured line is the formatted message, the raw arguments and the
 * messages of any attached throwable chain, together with its level ({@code TRACE}, {@code DEBUG},
 * {@code INFO}, {@code WARN}, {@code ERROR}; JUL levels mapped onto these).
 */
public final class LogCapture implements AutoCloseable {

  private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
  private final Level previousLevel = root.getLevel();
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
  private final List<Line> julLines = new ArrayList<>();
  private final java.util.logging.Logger julRoot = LogManager.getLogManager().getLogger("");
  private final java.util.logging.Level previousJulLevel = julRoot.getLevel();
  private final Handler julHandler =
      new Handler() {
        @Override
        public void publish(LogRecord record) {
          synchronized (julLines) {
            StringBuilder sb = new StringBuilder(String.valueOf(record.getMessage()));
            if (record.getParameters() != null) {
              sb.append(' ').append(Arrays.toString(record.getParameters()));
            }
            for (Throwable t = record.getThrown(); t != null; t = t.getCause()) {
              sb.append(' ').append(t);
            }
            julLines.add(new Line(julLevel(record.getLevel()), sb.toString()));
          }
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
      };

  public LogCapture() {
    root.setLevel(Level.TRACE);
    appender.start();
    root.addAppender(appender);
    julHandler.setLevel(java.util.logging.Level.ALL);
    julRoot.setLevel(java.util.logging.Level.ALL);
    julRoot.addHandler(julHandler);
  }

  /** One captured line with its level. */
  public record Line(String level, String text) {}

  private static String julLevel(java.util.logging.Level level) {
    int v = level.intValue();
    if (v >= java.util.logging.Level.SEVERE.intValue()) {
      return "ERROR";
    }
    if (v >= java.util.logging.Level.WARNING.intValue()) {
      return "WARN";
    }
    if (v >= java.util.logging.Level.INFO.intValue()) {
      return "INFO";
    }
    if (v >= java.util.logging.Level.FINE.intValue()) {
      return "DEBUG";
    }
    return "TRACE";
  }

  /** Every captured line with its level. */
  public List<Line> entries() {
    List<Line> lines = new ArrayList<>();
    for (ILoggingEvent e : List.copyOf(appender.list)) {
      StringBuilder sb = new StringBuilder(e.getFormattedMessage());
      if (e.getArgumentArray() != null) {
        sb.append(' ').append(Arrays.toString(e.getArgumentArray()));
      }
      for (IThrowableProxy t = e.getThrowableProxy(); t != null; t = t.getCause()) {
        sb.append(' ').append(t.getClassName()).append(": ").append(t.getMessage());
      }
      lines.add(new Line(e.getLevel().toString(), sb.toString()));
    }
    synchronized (julLines) {
      lines.addAll(julLines);
    }
    return lines;
  }

  /** Every captured line (any level). */
  public List<String> lines() {
    return entries().stream().map(Line::text).toList();
  }

  /** The captured lines of one level ({@code "WARN"}, {@code "ERROR"}, ...). */
  public List<String> lines(String level) {
    return entries().stream().filter(l -> l.level().equals(level)).map(Line::text).toList();
  }

  @Override
  public void close() {
    root.detachAppender(appender);
    appender.stop();
    root.setLevel(previousLevel);
    julRoot.removeHandler(julHandler);
    julRoot.setLevel(previousJulLevel);
  }
}
