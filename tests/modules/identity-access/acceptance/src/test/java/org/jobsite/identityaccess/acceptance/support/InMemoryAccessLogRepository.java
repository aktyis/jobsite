package org.jobsite.identityaccess.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;
import org.jobsite.identityaccess.domain.model.AccessLogPage;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;

/**
 * Fake {@link AccessLogRepository}: append-only list (no update/delete path, INV-BC01-13). Search
 * is newest first ({@code occurredAt} desc, then latest appended first for equal instants); {@code
 * from} inclusive, {@code to} exclusive; {@code null} filter fields match everything.
 */
public final class InMemoryAccessLogRepository implements AccessLogRepository {

  private record Row(long seq, AccessLogEntry entry) {}

  private final List<Row> rows = new ArrayList<>();

  @Override
  public synchronized void append(AccessLogEntry entry) {
    rows.add(new Row(rows.size(), entry));
  }

  @Override
  public synchronized AccessLogPage search(AccessLogFilter filter, int page, int size) {
    List<AccessLogEntry> matching =
        rows.stream()
            .filter(r -> matches(filter, r.entry()))
            .sorted(
                Comparator.comparing((Row r) -> r.entry().occurredAt())
                    .thenComparingLong(Row::seq)
                    .reversed())
            .map(Row::entry)
            .toList();
    int from = (int) Math.min((long) page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return new AccessLogPage(matching.subList(from, to), page, size, matching.size());
  }

  private static boolean matches(AccessLogFilter f, AccessLogEntry e) {
    if (f.userAccountId() != null && !f.userAccountId().equals(e.userAccountId())) {
      return false;
    }
    if (f.eventTypes() != null
        && !f.eventTypes().isEmpty()
        && !f.eventTypes().contains(e.eventType())) {
      return false;
    }
    if (f.from() != null && e.occurredAt().isBefore(f.from())) {
      return false;
    }
    if (f.to() != null && !e.occurredAt().isBefore(f.to())) {
      return false;
    }
    if (f.sourceIp() != null
        && (e.sourceIp() == null || !e.sourceIp().getHostAddress().equals(f.sourceIp()))) {
      return false;
    }
    return true;
  }

  /** Every entry in append order (test inspection, e.g. the no-secrets scan). */
  public synchronized List<AccessLogEntry> all() {
    return rows.stream().map(Row::entry).toList();
  }
}
