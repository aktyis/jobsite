package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ordered record of every call that reached a port fake or the matching-policy lock (package
 * section 13.2 preamble: "recording call order"). One log is shared by all fakes of a harness.
 */
public final class CallLog {

  /** One call: {@code port.method} is the {@link #key()}. */
  public record Call(String port, String method, List<Object> args) {

    public String key() {
      return port + "." + method;
    }

    public Object arg(int index) {
      return args.get(index);
    }
  }

  private final List<Call> calls = Collections.synchronizedList(new ArrayList<>());

  void record(String port, String method, Object... args) {
    calls.add(new Call(port, method, java.util.Arrays.asList(args)));
  }

  public List<Call> all() {
    synchronized (calls) {
      return List.copyOf(calls);
    }
  }

  /** The calls of one {@code port.method}, in order. */
  public List<Call> of(String key) {
    return all().stream().filter(c -> c.key().equals(key)).toList();
  }

  public int count(String key) {
    return of(key).size();
  }

  public int size() {
    return calls.size();
  }

  /** The keys of every call, in order. */
  public List<String> sequence() {
    return all().stream().map(Call::key).toList();
  }
}
