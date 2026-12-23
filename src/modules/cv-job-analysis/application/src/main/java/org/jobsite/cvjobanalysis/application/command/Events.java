package org.jobsite.cvjobanalysis.application.command;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.cvjobanalysis.domain.event.JobRequirementProfileRebuilt;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseCompleted;
import org.jobsite.cvjobanalysis.domain.event.ResumeParseFailed;
import org.jobsite.cvjobanalysis.domain.event.SeekerMatchingProfileRebuilt;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;

/**
 * Publishes the integration events of a saved aggregate (package section 8.1); counts and ids only.
 */
final class Events {

  private Events() {}

  static void publish(EventPublisher publisher, ParsedResume p) {
    List<IntegrationEvent> out = new ArrayList<>();
    for (DomainEvent e : p.pullDomainEvents()) {
      if (e instanceof ResumeParseCompleted) {
        out.add(
            new ResumeParsed(
                p.jobSeekerId(),
                p.resumeId().value(),
                p.id().value(),
                p.detectedLanguage(),
                p.taxonomyVersion(),
                p.fieldCount(),
                p.needsReviewCount()));
      } else if (e instanceof ResumeParseFailed f) {
        out.add(
            new ResumeParsingFailed(
                p.jobSeekerId(), p.resumeId().value(), p.id().value(), f.reason().name()));
      }
    }
    send(publisher, out);
  }

  static <I extends Identifier> void publishProfile(
      EventPublisher publisher, AggregateRoot<I> aggregate) {
    List<IntegrationEvent> out = new ArrayList<>();
    for (DomainEvent e : aggregate.pullDomainEvents()) {
      if (e instanceof SeekerMatchingProfileRebuilt r) {
        out.add(new SeekerMatchingProfileUpdated(r.jobSeekerId(), r.profileVersion()));
      } else if (e instanceof JobRequirementProfileRebuilt r) {
        out.add(new JobRequirementProfileUpdated(r.jobPostingId(), r.profileVersion()));
      }
    }
    send(publisher, out);
  }

  private static void send(EventPublisher publisher, List<IntegrationEvent> out) {
    if (!out.isEmpty()) {
      publisher.publishAll(out);
    }
  }
}
