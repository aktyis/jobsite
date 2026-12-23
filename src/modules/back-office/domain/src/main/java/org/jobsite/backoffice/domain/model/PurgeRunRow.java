package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.UUID;

/** One purge run of BC-10. */
public record PurgeRunRow(
    UUID runId, Instant startedAt, Instant finishedAt, String status, long count) {}
