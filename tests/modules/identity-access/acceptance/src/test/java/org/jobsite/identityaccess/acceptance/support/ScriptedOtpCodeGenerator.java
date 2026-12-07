package org.jobsite.identityaccess.acceptance.support;

import java.util.ArrayDeque;
import java.util.Deque;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;

/**
 * Fixed-code generator (package §5.1, §13.2 {@code FixedOtpCodeGenerator("123456")}): returns the
 * queued codes first, then always the default code. A test queues a different code when it must
 * tell an old code from a new one.
 */
public final class ScriptedOtpCodeGenerator implements OtpCodeGenerator {

  private final String defaultCode;
  private final Deque<String> queued = new ArrayDeque<>();

  public ScriptedOtpCodeGenerator(String defaultCode) {
    this.defaultCode = defaultCode;
  }

  /** The next generated codes, in order. */
  public synchronized ScriptedOtpCodeGenerator thenReturn(String... codes) {
    for (String code : codes) {
      queued.addLast(code);
    }
    return this;
  }

  @Override
  public synchronized OtpCode generate() {
    String code = queued.isEmpty() ? defaultCode : queued.removeFirst();
    return new OtpCode(code);
  }
}
