package org.jobsite.jobseekerprofile.application.command;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.model.SignedUrl;
import org.jobsite.jobseekerprofile.domain.model.SkillStatus;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;
import org.jobsite.jobseekerprofile.domain.port.IdentityProvisioning;
import org.jobsite.jobseekerprofile.domain.port.ParsedResumeSource;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;

/** Port test doubles for the application unit tests. */
public final class Fakes {

  private Fakes() {}

  /** Keeps every published event. */
  public static final class Publisher implements EventPublisher {
    public final List<IntegrationEvent> events = new ArrayList<>();

    @Override
    public void publish(IntegrationEvent event) {
      events.add(event);
    }

    @Override
    public void publishAll(Collection<? extends IntegrationEvent> all) {
      events.addAll(all);
    }

    public <E> List<E> of(Class<E> type) {
      return events.stream().filter(type::isInstance).map(type::cast).toList();
    }
  }

  /** Stores everything, counts deletes; PDF only, 5 MB. */
  public static final class Documents implements DocumentStore {
    public static final long MAX = 5L * 1024 * 1024;
    public final List<DocumentId> stored = new ArrayList<>();
    public final List<DocumentId> deleted = new ArrayList<>();

    @Override
    public Result<DocumentId> store(
        JobSeekerId owner,
        SeekerDocumentPurpose purpose,
        String fileName,
        String contentType,
        InputStream content,
        long sizeBytes) {
      DocumentId id = new DocumentId(UUID.randomUUID());
      stored.add(id);
      return Result.success(id);
    }

    @Override
    public Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
      return Result.success(
          new SignedUrl(URI.create("https://files.example/" + id.value()), Instant.EPOCH));
    }

    @Override
    public Result<Void> delete(DocumentId id) {
      deleted.add(id);
      return Result.success();
    }

    @Override
    public UploadRules uploadRules(SeekerDocumentPurpose purpose) {
      return new UploadRules(List.of("application/pdf"), MAX);
    }
  }

  /** Knows JAVA, SQL (active), COBOL (retired), occupation 2512, program TP-1, level BACHELOR. */
  public static final class Taxonomy implements TaxonomyReader {
    @Override
    public Optional<SkillStatus> skillStatus(SkillCode code) {
      return switch (code.value()) {
        case "JAVA", "SQL" -> Optional.of(SkillStatus.ACTIVE);
        case "COBOL" -> Optional.of(SkillStatus.RETIRED);
        default -> Optional.empty();
      };
    }

    @Override
    public boolean occupationExists(OccupationCode code) {
      return code.value().equals("2512");
    }

    @Override
    public boolean trainingProgramExists(TrainingProgramCode code) {
      return code.value().equals("TP-1");
    }

    @Override
    public boolean referenceValueExists(ReferenceList list, String code) {
      return Set.of("BACHELOR", "IT").contains(code);
    }
  }

  /** Answers {@link #answer}. */
  public static final class ParsedResumes implements ParsedResumeSource {
    public Result<List<ExtractedField>> answer = Result.success(List.of());

    @Override
    public Result<List<ExtractedField>> findExtractedFields(UUID parsedResumeId) {
      return answer;
    }
  }

  /** Creates accounts and remembers the language asked for. */
  public static final class Identity implements IdentityProvisioning {
    public final List<Language> languages = new ArrayList<>();

    @Override
    public Result<UserAccountId> createSeekerAccount(
        String email, String mobileE164, char[] password, Language preferredLanguage) {
      languages.add(preferredLanguage);
      return Result.success(new UserAccountId(UUID.randomUUID()));
    }

    @Override
    public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
      return Result.success();
    }
  }
}
