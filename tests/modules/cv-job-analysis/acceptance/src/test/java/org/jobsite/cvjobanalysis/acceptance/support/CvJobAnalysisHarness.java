package org.jobsite.cvjobanalysis.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.describe;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisApplicationModule;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisDependencies;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisSettings;
import org.jobsite.cvjobanalysis.application.process.ReNormalizationWorker;
import org.jobsite.cvjobanalysis.application.query.ExpandQuery;
import org.jobsite.cvjobanalysis.application.query.GetExtractedFields;
import org.jobsite.cvjobanalysis.application.query.GetJobRequirementProfile;
import org.jobsite.cvjobanalysis.application.query.GetSeekerMatchingProfile;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * BC-09 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * CvJobAnalysisApplicationModule.handlers(new CvJobAnalysisDependencies(...))} on an {@link
 * InMemoryBus}, repositories and ports replaced by the fakes of this package, {@link MutableClock},
 * {@link SequentialIdGenerator}, a module-bound {@link RecordingEventPublisher} behind a {@link
 * FaultyEventPublisher}. The {@link ReNormalizationWorker} is driven by {@code processNext()} (no
 * scheduler). Incoming events go through {@link EnvelopeFactory} and {@link #deliver}, which
 * emulates the inbox transaction: every in-memory store is snapshotted first and restored when the
 * handler fails or throws (the bus does not roll fakes back).
 *
 * <p>Seed helpers use subscriber deliveries only; reads go through the module's queries (the three
 * {@code contracts.api} facades live in infrastructure, so level A asks the same queries) and the
 * in-memory repositories (read-back is allowed, §10.3).
 */
public final class CvJobAnalysisHarness {

  public static final Instant T0 = Instant.parse("2026-12-22T09:00:00Z");
  public static final ModuleId MODULE = new ModuleId("cv-job-analysis");

  public static final String ON_RESUME_UPLOADED = "cv-job-analysis.OnResumeUploaded";
  public static final String ON_PROFILE_UPDATED = "cv-job-analysis.OnProfileUpdated";
  public static final String ON_CORRECTED_FEEDBACK =
      "cv-job-analysis.OnParsedInformationCorrectedRecordFeedback";
  public static final String ON_CORRECTED_REBUILD =
      "cv-job-analysis.OnParsedInformationCorrectedRebuild";
  public static final String ON_ACCOUNT_DELETION = "cv-job-analysis.OnAccountDeletionRequested";
  public static final String ON_REACTIVATED = "cv-job-analysis.OnJobSeekerReactivated";
  public static final String ON_JOB_PUBLISHED = "cv-job-analysis.OnJobPublished";
  public static final String ON_JOB_UPDATED = "cv-job-analysis.OnJobUpdated";
  public static final String ON_TAXONOMY_UPDATED = "cv-job-analysis.OnTaxonomyUpdated";
  public static final String ON_SETTING_CHANGED = "cv-job-analysis.OnSystemSettingChanged";

  public static final String THRESHOLD_KEY = "cv-job-analysis.low-confidence-threshold";
  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad09"));

  /** An uploaded CV: the BC-04 resume id, the document and the marker the fakes recognise. */
  public record Cv(UUID resumeId, DocumentId document, String marker) {}

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final FaultyEventPublisher publisher = new FaultyEventPublisher(events);

  public final InMemoryParsedResumeRepository parsedResumes = new InMemoryParsedResumeRepository();
  public final InMemorySeekerAnalysisRepository seekerAnalyses =
      new InMemorySeekerAnalysisRepository();
  public final InMemoryJobAnalysisRepository jobAnalyses = new InMemoryJobAnalysisRepository();
  public final InMemoryReNormalizationTaskRepository tasks =
      new InMemoryReNormalizationTaskRepository();
  public final InMemoryPurgedSeekerRepository purged = new InMemoryPurgedSeekerRepository();
  public final FakeSeekerLock seekerLock = new FakeSeekerLock();
  public final FakeAnalysisSettingsStore settings = new FakeAnalysisSettingsStore();
  public final FakeTextExtractor extractor = new FakeTextExtractor();
  public final FakeTranslator translator = new FakeTranslator();
  public final FakeLanguageModel languageModel = new FakeLanguageModel();
  public final FakeTaxonomyReader taxonomy = new FakeTaxonomyReader();
  public final FakeSeekerProfileReader seekerProfiles = new FakeSeekerProfileReader();
  public final FakeJobPostingReader jobPostings = new FakeJobPostingReader();

  public final CvJobAnalysisDependencies deps;
  public final InMemoryBus bus;
  public final ReNormalizationWorker worker;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xC0001L);

  public CvJobAnalysisHarness() {
    this(CvJobAnalysisSettings.defaults());
  }

  /** The module with other settings (e.g. a re-normalization batch of 1). */
  public CvJobAnalysisHarness(CvJobAnalysisSettings moduleSettings) {
    deps =
        new CvJobAnalysisDependencies(
            parsedResumes,
            seekerAnalyses,
            jobAnalyses,
            tasks,
            purged,
            seekerLock,
            settings,
            extractor,
            translator,
            languageModel,
            taxonomy,
            seekerProfiles,
            jobPostings,
            new TextSimilarity(),
            moduleSettings,
            clock,
            ids,
            publisher);
    bus = InMemoryBus.of(CvJobAnalysisApplicationModule.handlers(deps));
    worker = CvJobAnalysisApplicationModule.reNormalizationWorker(deps, bus);
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(parsedResumes, seekerAnalyses, jobAnalyses, tasks, purged, settings);
  }

  /**
   * Runs the named subscriber like one inbox row: a {@code Failure} or an exception rolls the
   * in-memory stores back (the exception is rethrown).
   */
  public Result<Void> deliver(String handler, EventEnvelope<?> envelope) {
    List<Object> images = stores().stream().map(Snapshottable::snapshot).toList();
    boolean ok = false;
    try {
      Result<Void> result = bus.deliver(handler, envelope);
      ok = result.isSuccess();
      return result;
    } finally {
      if (!ok) {
        for (int i = 0; i < images.size(); i++) {
          stores().get(i).restore(images.get(i));
        }
      }
    }
  }

  /** Delivers and expects Success. */
  public void deliverOk(String handler, EventEnvelope<?> envelope) {
    Result<Void> r = deliver(handler, envelope);
    assertThat(r.isSuccess()).as("seed: %s -> %s", handler, describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ identities

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  public JobSeekerId newSeeker() {
    return new JobSeekerId(nextUuid());
  }

  public JobPostingId newPosting() {
    return new JobPostingId(nextUuid());
  }

  public EmployerId newEmployer() {
    return new EmployerId(nextUuid());
  }

  // ------------------------------------------------------------------ CV parsing (#3)

  /** A document whose extracted text carries a unique marker; the language model recognises it. */
  public Cv givenCv(Language dominant, EntityMention... mentions) {
    UUID resumeId = nextUuid();
    DocumentId doc = new DocumentId(nextUuid());
    String marker = "CV-MARKER-" + resumeId;
    extractor.text(doc, "Curriculum vitae " + marker);
    languageModel.whenContains(marker, FakeLanguageModel.analysis(dominant, mentions));
    return new Cv(resumeId, doc, marker);
  }

  public EventEnvelope<ResumeUploaded> resumeUploaded(JobSeekerId seeker, Cv cv, String type) {
    return envelopes.envelope(new ResumeUploaded(seeker, cv.resumeId(), cv.document(), type));
  }

  public Result<Void> upload(JobSeekerId seeker, Cv cv) {
    return deliver(ON_RESUME_UPLOADED, resumeUploaded(seeker, cv, "pdf"));
  }

  /** Uploads and expects Success; returns the {@code parsedResumeId} of the #10 / #11 event. */
  public ParsedResumeId givenParsed(JobSeekerId seeker, Cv cv) {
    Result<Void> r = upload(seeker, cv);
    assertThat(r.isSuccess()).as("seed: upload -> %s", describe(r)).isTrue();
    return parsedResumeIdOf(cv);
  }

  public ParsedResumeId parsedResumeIdOf(Cv cv) {
    ParsedResume p =
        parsedResumes
            .findByResumeId(new ResumeId(cv.resumeId()))
            .orElseThrow(() -> new AssertionError("no ParsedResume for " + cv.resumeId()));
    return p.id();
  }

  public ParsedResume parsed(Cv cv) {
    return parsedResumes
        .findByResumeId(new ResumeId(cv.resumeId()))
        .orElseThrow(() -> new AssertionError("no ParsedResume for " + cv.resumeId()));
  }

  public List<ExtractedFieldView> fields(ParsedResumeId id) {
    Result<List<ExtractedFieldView>> r = bus.ask(new GetExtractedFields(id));
    assertThat(r.isSuccess()).as("read: fields -> %s", describe(r)).isTrue();
    return r.value();
  }

  // ------------------------------------------------------------------ seeker events

  public EventEnvelope<ProfileUpdated> profileUpdated(JobSeekerId seeker) {
    return envelopes.envelope(new ProfileUpdated(seeker, List.of("SKILLS")));
  }

  public Result<Void> profileUpdate(JobSeekerId seeker) {
    return deliver(ON_PROFILE_UPDATED, profileUpdated(seeker));
  }

  public EventEnvelope<ParsedInformationCorrected> corrected(
      JobSeekerId seeker, UUID resumeId, List<UUID> fields) {
    return envelopes.envelope(new ParsedInformationCorrected(seeker, resumeId, fields));
  }

  public EventEnvelope<JobSeekerReactivated> reactivated(JobSeekerId seeker) {
    return envelopes.envelope(new JobSeekerReactivated(seeker, true, clock.instant()));
  }

  public EventEnvelope<AccountDeletionRequested> deletionRequested(JobSeekerId seeker) {
    return envelopes.envelope(new AccountDeletionRequested(seeker, clock.instant()));
  }

  public Result<Void> purge(JobSeekerId seeker) {
    return deliver(ON_ACCOUNT_DELETION, deletionRequested(seeker));
  }

  // ------------------------------------------------------------------ job events

  public EventEnvelope<JobPublished> jobPublished(
      JobPostingId id, EmployerId employer, PostingSourceType source) {
    return envelopes.envelope(
        new JobPublished(
            id, employer, source, clock.instant(), java.time.LocalDate.of(2027, 1, 31)));
  }

  public Result<Void> publishJob(JobPostingId id, EmployerId employer) {
    return deliver(ON_JOB_PUBLISHED, jobPublished(id, employer, PostingSourceType.EMPLOYER));
  }

  public Result<Void> updateJob(JobPostingId id, String... changedFields) {
    return deliver(ON_JOB_UPDATED, envelopes.envelope(new JobUpdated(id, List.of(changedFields))));
  }

  // ------------------------------------------------------------------ taxonomy and settings

  public Result<Void> taxonomyUpdated(long version, TaxonomyChange... changes) {
    return deliver(
        ON_TAXONOMY_UPDATED,
        envelopes.envelope(new TaxonomyUpdated(new TaxonomyVersion(version), List.of(changes))));
  }

  public Result<Void> settingChanged(String key, String value) {
    return deliver(
        ON_SETTING_CHANGED, envelopes.envelope(new SystemSettingChanged(key, value, ADMIN)));
  }

  // ------------------------------------------------------------------ reads

  public Result<SeekerMatchingProfileView> seekerProfile(JobSeekerId seeker) {
    return bus.ask(new GetSeekerMatchingProfile(seeker));
  }

  public SeekerMatchingProfileView seekerView(JobSeekerId seeker) {
    Result<SeekerMatchingProfileView> r = seekerProfile(seeker);
    assertThat(r.isSuccess()).as("read: seeker profile -> %s", describe(r)).isTrue();
    return r.value();
  }

  public Result<JobRequirementProfileView> jobProfile(JobPostingId id) {
    return bus.ask(new GetJobRequirementProfile(id));
  }

  public JobRequirementProfileView jobView(JobPostingId id) {
    Result<JobRequirementProfileView> r = jobProfile(id);
    assertThat(r.isSuccess()).as("read: job profile -> %s", describe(r)).isTrue();
    return r.value();
  }

  public Result<ExpandedQuery> expand(String text, Language language) {
    return bus.ask(new ExpandQuery(text, language));
  }

  // ------------------------------------------------------------------ events

  public <E extends IntegrationEvent> List<E> published(Class<E> type) {
    return events.eventsOfType(type);
  }

  public ResumeParsed lastResumeParsed() {
    List<ResumeParsed> all = published(ResumeParsed.class);
    assertThat(all).as("a ResumeParsed was published").isNotEmpty();
    return all.get(all.size() - 1);
  }
}
