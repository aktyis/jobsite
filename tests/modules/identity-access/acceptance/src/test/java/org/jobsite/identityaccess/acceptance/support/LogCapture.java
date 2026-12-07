package org.jobsite.identityaccess.acceptance.support;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;
import org.slf4j.LoggerFactory;

/**
 * Captures "all log appenders" for the no-secrets check (T-BC01-A26) and log assertions (A37):
 * everything written through SLF4J/Logback (root logger, level ALL), {@code java.util.logging} /
 * {@code System.Logger} (root handler, level ALL) and {@code System.out}/{@code System.err} while
 * open. Messages are formatted with their arguments and stack traces.
 */
public final class LogCapture implements AutoCloseable {

  private final Logger logbackRoot;
  private final Level previousLogbackLevel;
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
  private final java.util.logging.Logger julRoot;
  private final java.util.logging.Level previousJulLevel;
  private final List<String> julLines = new ArrayList<>();
  private final Handler julHandler;
  private final PrintStream previousOut;
  private final PrintStream previousErr;
  private final ByteArrayOutputStream console = new ByteArrayOutputStream();

  private LogCapture() {
    logbackRoot = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    previousLogbackLevel = logbackRoot.getLevel();
    logbackRoot.setLevel(Level.TRACE);
    appender.start();
    logbackRoot.addAppender(appender);

    julRoot = LogManager.getLogManager().getLogger("");
    previousJulLevel = julRoot.getLevel();
    julRoot.setLevel(java.util.logging.Level.ALL);
    SimpleFormatter formatter = new SimpleFormatter();
    julHandler =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            synchronized (julLines) {
              julLines.add(formatter.format(record));
            }
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    julHandler.setLevel(java.util.logging.Level.ALL);
    julRoot.addHandler(julHandler);

    previousOut = System.out;
    previousErr = System.err;
    PrintStream tee = new PrintStream(console, true, StandardCharsets.UTF_8);
    System.setOut(tee);
    System.setErr(tee);
  }

  /** Starts capturing. */
  public static LogCapture start() {
    return new LogCapture();
  }

  /** Everything captured so far, one string. */
  public String text() {
    StringBuilder sb = new StringBuilder();
    for (ILoggingEvent e : appender.list) {
      sb.append(e.getLevel()).append(' ').append(e.getLoggerName()).append(' ');
      sb.append(e.getFormattedMessage()).append('\n');
      IThrowableProxy t = e.getThrowableProxy();
      if (t != null) {
        sb.append(ThrowableProxyUtil.asString(t)).append('\n');
      }
      if (e.getKeyValuePairs() != null) {
        sb.append(e.getKeyValuePairs()).append('\n');
      }
      if (e.getMDCPropertyMap() != null) {
        sb.append(e.getMDCPropertyMap()).append('\n');
      }
    }
    synchronized (julLines) {
      julLines.forEach(sb::append);
    }
    sb.append(console.toString(StandardCharsets.UTF_8));
    return sb.toString();
  }

  /** Formats a throwable the way a log appender would. */
  public static String stackTrace(Throwable t) {
    StringWriter w = new StringWriter();
    t.printStackTrace(new PrintWriter(w));
    return w.toString();
  }

  @Override
  public void close() {
    System.setOut(previousOut);
    System.setErr(previousErr);
    julRoot.removeHandler(julHandler);
    julRoot.setLevel(previousJulLevel);
    logbackRoot.detachAppender(appender);
    logbackRoot.setLevel(previousLogbackLevel);
    appender.stop();
  }
}
