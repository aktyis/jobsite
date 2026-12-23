package org.jobsite.notification.integration.support;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.slf4j.LoggerFactory;

/**
 * Captures log events with their level while open (Q-BC03-PL-08: {@code System.Logger} is routed to
 * SLF4J/Logback by {@code slf4j-jdk-platform-logging}).
 */
public final class LogCapture implements AutoCloseable {

  /** One captured event: level name ({@code WARN}, {@code INFO}, ...) and formatted message. */
  public record Line(String level, String message) {}

  private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
  private final Logger module = (Logger) LoggerFactory.getLogger("org.jobsite");
  private final Level previousLevel = module.getLevel();
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  public LogCapture() {
    module.setLevel(Level.TRACE); // only the project's loggers: JDBC TRACE logs bind values
    appender.start();
    root.addAppender(appender);
  }

  public List<Line> lines() {
    return ours().stream()
        .map(e -> new Line(e.getLevel().toString(), e.getFormattedMessage()))
        .toList();
  }

  /**
   * Every captured event as text: level, formatted message, arguments' rendering and the messages
   * of an attached throwable chain (so personal data inside a logged exception is seen too).
   */
  public List<String> texts() {
    return ours().stream().map(LogCapture::text).toList();
  }

  private List<ILoggingEvent> ours() {
    return List.copyOf(appender.list).stream()
        .filter(e -> e.getLoggerName() != null && e.getLoggerName().startsWith("org.jobsite"))
        .toList();
  }

  private static String text(ILoggingEvent e) {
    StringBuilder b = new StringBuilder(e.getLevel().toString()).append(' ');
    b.append(e.getFormattedMessage());
    for (IThrowableProxy t = e.getThrowableProxy(); t != null; t = t.getCause()) {
      b.append(" | ").append(t.getClassName()).append(": ").append(t.getMessage());
    }
    return b.toString();
  }

  /** WARN (or higher) lines whose message contains {@code text}. */
  public List<Line> warningsContaining(String text) {
    return lines().stream()
        .filter(l -> l.level().equals("WARN") || l.level().equals("ERROR"))
        .filter(l -> l.message() != null && l.message().contains(text))
        .toList();
  }

  @Override
  public void close() {
    root.detachAppender(appender);
    appender.stop();
    module.setLevel(previousLevel);
  }
}
