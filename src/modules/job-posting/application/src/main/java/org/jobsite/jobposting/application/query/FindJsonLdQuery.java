package org.jobsite.jobposting.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record FindJsonLdQuery(JobPostingId id) implements Query<Optional<String>> {}
