package org.jobsite.jobseekerprofile.application.command;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.domain.model.Address;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.Money;
import org.jobsite.jobseekerprofile.domain.model.PersonName;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.jobsite.jobseekerprofile.domain.model.SocialLink;
import org.jobsite.jobseekerprofile.domain.model.UserText;

/** EditProfileSection (US-07, US-08): replaces one section, publishes #4. */
public final class EditProfileSectionHandler
    implements CommandHandler<EditProfileSectionCommand, Void> {

  private final Seekers seekers;
  private final SectionMapper mapper;
  private final EventPublisher events;

  public EditProfileSectionHandler(Seekers seekers, SectionMapper mapper, EventPublisher events) {
    this.seekers = seekers;
    this.mapper = mapper;
    this.events = events;
  }

  @Override
  public Class<EditProfileSectionCommand> commandType() {
    return EditProfileSectionCommand.class;
  }

  @Override
  public Result<Void> handle(EditProfileSectionCommand c) {
    if (c.section() == null || c.data() == null || c.data().section() != c.section()) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    Result<Void> r =
        seekers.change(
            c.jobSeekerId(),
            s -> {
              Result<Void> state = s.checkEditable();
              return state.isFailure() ? state : apply(s, c.data());
            });
    if (r.isSuccess()) {
      events.publish(new ProfileUpdated(c.jobSeekerId(), List.of(c.section().name())));
    }
    return r;
  }

  private Result<Void> apply(JobSeeker s, SectionData data) {
    return switch (data) {
      case SectionData.Personal p -> {
        Result<PersonName> name = PersonName.of(p.firstName(), p.lastName());
        yield name.isFailure()
            ? Result.failure(name.error())
            : s.changePersonal(name.value(), p.gender(), p.preferredLanguage());
      }
      case SectionData.Education e -> mapper.education(e).flatMap(s::replaceEducation);
      case SectionData.Experience e -> mapper.experience(e).flatMap(s::replaceExperience);
      case SectionData.Skills k -> mapper.skills(k, s.skillEntries()).flatMap(s::replaceSkills);
      case SectionData.Training t -> mapper.training(t).flatMap(s::replaceTraining);
      case SectionData.RecentSalary m -> {
        Result<Optional<Money>> salary = mapper.salary(m);
        yield salary.isFailure()
            ? Result.failure(salary.error())
            : s.changeRecentSalary(salary.value().orElse(null));
      }
      case SectionData.Addresses a -> {
        Result<Optional<Address>> current = mapper.address(a.current());
        Result<Optional<Address>> permanent = mapper.address(a.permanent());
        if (current.isFailure()) {
          yield Result.failure(current.error());
        }
        yield permanent.isFailure()
            ? Result.failure(permanent.error())
            : s.changeAddresses(current.value().orElse(null), permanent.value().orElse(null));
      }
      case SectionData.SocialAndBio b -> {
        Result<List<SocialLink>> links = mapper.links(b);
        Result<UserText> bio = UserText.ofNullable(b.bio(), b.language());
        Result<UserText> statement = UserText.ofNullable(b.personalStatement(), b.language());
        Result<Void> first = Result.firstFailure(links, bio, statement);
        yield first.isFailure()
            ? first
            : s.changeSocialAndBio(links.value(), bio.value(), statement.value());
      }
    };
  }
}
