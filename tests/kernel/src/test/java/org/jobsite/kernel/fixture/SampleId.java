package org.jobsite.kernel.fixture;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Test-only typed id (Foundations §3.2 pattern), used by the kernel fixtures. */
public record SampleId(UUID value) implements TypedId {}
