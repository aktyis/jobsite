package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.application.EmployerApplicationModule;
import org.jobsite.employer.application.query.EmployerQueries;
import org.jobsite.employer.application.query.GetMyEmployerQuery;
import org.jobsite.employer.application.query.GetUploadRulesQuery;
import org.jobsite.employer.application.query.GetVerificationStatusQuery;
import org.jobsite.employer.application.query.ListCompanyDocumentsQuery;
import org.jobsite.employer.application.query.MemberDto;
import org.jobsite.employer.application.query.MyEmployerDto;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.Employer;
import org.junit.jupiter.api.Test;

/** Mutation audit T7-T10: unknown employers, query mappings, BC-03 failures, boundaries, trace. */
class UnknownEmployerAndQueriesTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Requests requests = new Fixtures.Requests();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final CompensationTest.Store store = new CompensationTest.Store();
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final UserAccountId officer = new UserAccountId(UUID.randomUUID());
  private final Employer employer = employers.put(Fixtures.activeEmployer(owner, "C-U1"));
  private final EmployerId unknown = new EmployerId(UUID.randomUUID());
  private final DocumentId anyDocument = new DocumentId(UUID.randomUUID());
  private final Duration ttl = Duration.ofMinutes(5);

  private static void assertCode(Result<?> r, String code) {
    assertThat(r).isNotNull();
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  @SuppressWarnings("unchecked")
  private <R> Result<R> ask(Query<R> query) {
    for (QueryHandler<?, ?> h : new EmployerQueries(employers, requests, store).handlers()) {
      if (h.queryType() == query.getClass()) {
        return ((QueryHandler<Query<R>, R>) h).handle(query);
      }
    }
    throw new AssertionError("no handler for " + query);
  }

  // ------------------------------------------------------------------ T7

  @Test
  void officerAdminAndDocumentCommandsOnAnUnknownEmployerAreNotFound() {
    assertCode(
        new OfficerDecisionHandler<>(
                ApproveVerificationCommand.class,
                ApproveVerificationCommand::employerId,
                true,
                (r, c, now) -> r.approve(c.officerId(), now),
                employers,
                requests,
                events,
                clock)
            .handle(new ApproveVerificationCommand(unknown, officer)),
        "EMPLOYER_NOT_FOUND");
    assertCode(
        new AdminActionHandler<>(
                BanEmployerCommand.class,
                BanEmployerCommand::id,
                (e, c, now) -> e.ban(c.reason(), now),
                employers,
                events,
                clock)
            .handle(new BanEmployerCommand(unknown, null, "fraud")),
        "EMPLOYER_NOT_FOUND");
    assertCode(
        new IssueCompanyDocumentUrlHandler(employers, store, ttl)
            .handle(
                new IssueCompanyDocumentUrlCommand(
                    unknown, anyDocument, TestActors.employerOwner(owner))),
        "EMPLOYER_NOT_FOUND");
    assertCode(
        new IssueVerificationDocumentUrlHandler(employers, store, ttl)
            .handle(new IssueVerificationDocumentUrlCommand(unknown, anyDocument, officer)),
        "EMPLOYER_NOT_FOUND");
    assertThat(employers.saves).isZero();
    assertThat(events.events()).isEmpty();
  }

  @Test
  void queriesOnAnUnknownEmployer() {
    assertCode(
        ask(new ListCompanyDocumentsQuery(unknown, TestActors.employerOwner(owner))),
        "EMPLOYER_NOT_FOUND");
    assertCode(
        ask(new GetVerificationStatusQuery(unknown, TestActors.employerOwner(owner))),
        "EMPLOYER_NOT_MEMBER");
  }

  // ------------------------------------------------------------------ T8

  @Test
  void myEmployerListsTheMembers() {
    MyEmployerDto dto = ask(new GetMyEmployerQuery(TestActors.employerOwner(owner))).value();

    assertThat(dto.members()).containsExactly(new MemberDto(owner, "OWNER", Fixtures.T0));
  }

  @Test
  void aThrowingDocumentStoreIsUnavailableForRulesAndUploads() {
    store.throwOnRules = new IllegalStateException("BC-03 down");

    assertCode(ask(new GetUploadRulesQuery()), "EMPLOYER_DOCUMENT_STORE_UNAVAILABLE");
    assertCode(
        new AddCompanyImageHandler(employers, store, events, clock)
            .handle(
                new AddCompanyImageCommand(
                    employer.id(),
                    "a.png",
                    "image/png",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner))),
        "EMPLOYER_DOCUMENT_STORE_UNAVAILABLE");
    assertThat(store.stored).isEmpty();
  }

  @Test
  void aDocumentWithoutATypeIsAFieldError() {
    assertCode(
        new UploadCompanyDocumentHandler(employers, store, events, clock)
            .handle(
                new UploadCompanyDocumentCommand(
                    employer.id(),
                    null,
                    "Certificate",
                    "application/pdf",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner))),
        "EMPLOYER_FIELD_INVALID");
    assertThat(store.stored).isEmpty();
  }

  // ------------------------------------------------------------------ T9

  @Test
  void theFacadeAcceptsPageSizeOne() {
    List<Object> asked = new ArrayList<>();
    CommandBus commands =
        new CommandBus() {
          @Override
          public <R> Result<R> send(Command<R> command) {
            throw new AssertionError();
          }

          @Override
          public <R> Result<R> send(Command<R> command, MessageContext context) {
            throw new AssertionError();
          }
        };
    QueryBus queries =
        new QueryBus() {
          @Override
          public <R> Result<R> ask(Query<R> query) {
            asked.add(query);
            return Result.success(null);
          }
        };

    EmployerApplicationModule.facade(commands, queries).search(null, 0, 1);

    assertThat(asked).hasSize(1);
  }

  // ------------------------------------------------------------------ T10

  @Test
  void anOfficerOpeningADocumentIsTracedWithTheOfficerId() {
    DocumentId doc =
        new UploadCompanyDocumentHandler(employers, store, events, clock)
            .handle(
                new UploadCompanyDocumentCommand(
                    employer.id(),
                    CompanyDocumentType.OTHER,
                    "Certificate",
                    "application/pdf",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner)))
            .value();
    List<String> lines = new ArrayList<>();

    Result<URI> url =
        new IssueVerificationDocumentUrlHandler(employers, store, ttl, recorder(lines))
            .handle(new IssueVerificationDocumentUrlCommand(employer.id(), doc, officer));

    assertThat(url.isSuccess()).isTrue();
    assertThat(lines)
        .singleElement()
        .asString()
        .startsWith("INFO ")
        .contains(officer.toString())
        .contains(doc.toString());
  }

  private static System.Logger recorder(List<String> lines) {
    return new System.Logger() {
      @Override
      public String getName() {
        return "test";
      }

      @Override
      public boolean isLoggable(Level level) {
        return true;
      }

      @Override
      public void log(Level level, ResourceBundle bundle, String msg, Throwable thrown) {
        lines.add(level.name() + " " + msg);
      }

      @Override
      public void log(Level level, ResourceBundle bundle, String format, Object... params) {
        lines.add(level.name() + " " + java.text.MessageFormat.format(format, params));
      }

      @Override
      public void log(Level level, Supplier<String> msg) {
        lines.add(level.name() + " " + msg.get());
      }
    };
  }
}
