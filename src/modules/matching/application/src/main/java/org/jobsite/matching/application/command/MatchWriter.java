package org.jobsite.matching.application.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.domain.event.MatchCrossedThreshold;
import org.jobsite.matching.domain.model.Match;

/** Saves one chunk of matches and publishes #14 for every crossing into ABOVE_THRESHOLD. */
final class MatchWriter {

  private MatchWriter() {}

  /** Returns how many matches crossed. */
  static int saveAndPublish(Collection<Match> matches, CommandDependencies d) {
    if (matches.isEmpty()) {
      return 0;
    }
    List<MatchGenerated> crossings = new ArrayList<>();
    for (Match m : matches) {
      for (var event : m.pullDomainEvents()) {
        if (event instanceof MatchCrossedThreshold crossed) {
          crossings.add(
              new MatchGenerated(
                  m.id().asKey(), m.id().jobSeekerId(), m.id().jobPostingId(), crossed.overall()));
        }
      }
    }
    d.matches().saveAll(matches);
    for (MatchGenerated event : crossings) {
      d.events().publish(event);
    }
    return crossings.size();
  }
}
