package org.jobsite.employer.infrastructure.persistence;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.CompanyDocument;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.CompanyProfile;
import org.jobsite.employer.domain.model.ContactInfo;
import org.jobsite.employer.domain.model.EmailAddress;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.model.EmployerSearchPage;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.RegistrationStep;
import org.jobsite.employer.domain.model.UserText;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.model.VerificationMethod;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link EmployerRepository} on plain JDBC over the {@code employer} schema. Optimistic locking by
 * {@code version}; named unique constraints become EMPLOYER_ errors; membership changes are
 * journaled from the aggregate's pending events (T-BC05-A22).
 */
public final class JdbcEmployerRepository implements EmployerRepository {

  private static final String COLUMNS =
      "id, company_id, registration_number, vat_number, email, mobile, preferred_language,"
          + " registration_step, status, status_reason, verification_status, verification_method,"
          + " verified_at, last_applied_verification_request_id, name, description,"
          + " description_language, industry_code, company_size_code, governorate, locality,"
          + " address_line, website, logo_document_id, registered_at, version";

  private final JdbcClient jdbc;

  public JdbcEmployerRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // ------------------------------------------------------------------ reads

  @Override
  public Optional<Employer> findById(EmployerId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM employer.employer WHERE id = :id")
        .param("id", id.value())
        .query((rs, n) -> row(rs))
        .optional()
        .map(this::load);
  }

  @Override
  public Optional<Employer> findByMemberUserAccountId(UserAccountId userAccountId) {
    return jdbc.sql(
            "SELECT employer_id FROM employer.employer_membership WHERE user_account_id = :u")
        .param("u", userAccountId.value())
        .query(UUID.class)
        .optional()
        .flatMap(e -> findById(new EmployerId(e)));
  }

  @Override
  public boolean existsByCompanyId(CompanyId companyId) {
    return jdbc.sql("SELECT count(*) FROM employer.employer WHERE company_id = :c")
            .param("c", companyId.value())
            .query(Long.class)
            .single()
        > 0;
  }

  @Override
  public boolean existsByRegistrationNumber(RegistrationNumber registrationNumber) {
    return jdbc.sql("SELECT count(*) FROM employer.employer WHERE registration_number = :r")
            .param("r", registrationNumber.value())
            .query(Long.class)
            .single()
        > 0;
  }

  @Override
  public EmployerSearchPage search(EmployerStatus status, int page, int size) {
    String where = status == null ? "" : " WHERE status = :s";
    var count = jdbc.sql("SELECT count(*) FROM employer.employer" + where);
    var list =
        jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM employer.employer"
                + where
                + " ORDER BY registered_at DESC, id LIMIT :limit OFFSET :offset");
    if (status != null) {
      count = count.param("s", status.name());
      list = list.param("s", status.name());
    }
    long total = count.query(Long.class).single();
    List<Employer> items =
        list
            .param("limit", size)
            .param("offset", (long) page * size)
            .query((rs, n) -> row(rs))
            .list()
            .stream()
            .map(this::load)
            .toList();
    return new EmployerSearchPage(items, total);
  }

  /** The employer row before the child tables are read. */
  private record Row(EmployerId id, long version, Employer.State partial) {}

  private Row row(ResultSet rs) throws SQLException {
    EmployerId id = new EmployerId(rs.getObject("id", UUID.class));
    CompanyIdentity identity =
        new CompanyIdentity(
            CompanyId.of(rs.getString("company_id")).value(),
            optional(rs.getString("registration_number"), RegistrationNumber::optional),
            optional(rs.getString("vat_number"), VatNumber::optional));
    ContactInfo contact =
        new ContactInfo(
            EmailAddress.of(rs.getString("email")).value(),
            MobileNumber.of(rs.getString("mobile")).value());
    String description = rs.getString("description");
    String website = rs.getString("website");
    String governorate = rs.getString("governorate");
    CompanyProfile profile =
        new CompanyProfile(
            rs.getString("name"),
            description == null
                ? null
                : new UserText(description, language(rs.getString("description_language"))),
            rs.getString("industry_code"),
            rs.getString("company_size_code"),
            governorate == null
                ? null
                : new Address(governorate, rs.getString("locality"), rs.getString("address_line")),
            website == null ? null : URI.create(website));
    UUID lastApplied = rs.getObject("last_applied_verification_request_id", UUID.class);
    UUID logo = rs.getObject("logo_document_id", UUID.class);
    String method = rs.getString("verification_method");
    Employer.State state =
        new Employer.State(
            identity,
            contact,
            language(rs.getString("preferred_language")),
            RegistrationStep.valueOf(rs.getString("registration_step")),
            EmployerStatus.valueOf(rs.getString("status")),
            rs.getString("status_reason"),
            VerificationStatus.valueOf(rs.getString("verification_status")),
            method == null ? null : VerificationMethod.valueOf(method),
            instant(rs.getTimestamp("verified_at")),
            lastApplied == null ? null : new VerificationRequestId(lastApplied),
            profile,
            logo == null ? null : new DocumentId(logo),
            List.of(),
            List.of(),
            List.of(),
            instant(rs.getTimestamp("registered_at")));
    return new Row(id, rs.getLong("version"), state);
  }

  private Employer load(Row row) {
    UUID id = row.id().value();
    List<DocumentId> images =
        jdbc.sql(
                "SELECT document_id FROM employer.company_image WHERE employer_id = :e"
                    + " ORDER BY position")
            .param("e", id)
            .query((rs, n) -> new DocumentId(rs.getObject(1, UUID.class)))
            .list();
    List<CompanyDocument> documents =
        jdbc.sql(
                "SELECT document_id, type, display_name, uploaded_at FROM employer.company_document"
                    + " WHERE employer_id = :e ORDER BY uploaded_at, document_id")
            .param("e", id)
            .query((rs, n) ->
                new CompanyDocument(
                    new DocumentId(rs.getObject(1, UUID.class)),
                    CompanyDocumentType.valueOf(rs.getString(2)),
                    rs.getString(3),
                    instant(rs.getTimestamp(4))))
            .list();
    List<EmployerMembership> members =
        jdbc.sql(
                "SELECT user_account_id, role, added_at FROM employer.employer_membership"
                    + " WHERE employer_id = :e ORDER BY added_at, user_account_id")
            .param("e", id)
            .query((rs, n) ->
                new EmployerMembership(
                    new UserAccountId(rs.getObject(1, UUID.class)),
                    MembershipRole.valueOf(rs.getString(2)),
                    instant(rs.getTimestamp(3))))
            .list();
    Employer.State p = row.partial();
    return Employer.rehydrate(
        row.id(),
        row.version(),
        new Employer.State(
            p.companyIdentity(),
            p.contact(),
            p.preferredLanguage(),
            p.registrationStep(),
            p.status(),
            p.statusReason(),
            p.verificationStatus(),
            p.verificationMethod(),
            p.verifiedAt(),
            p.lastAppliedVerificationRequestId(),
            p.profile(),
            p.logo(),
            images,
            documents,
            members,
            p.registeredAt()));
  }

  // ------------------------------------------------------------------ writes

  @Override
  public Result<Void> add(Employer employer) {
    try {
      var spec =
          jdbc.sql(
              "INSERT INTO employer.employer ("
                  + COLUMNS
                  + ") VALUES (:id, :companyId, :registrationNumber, :vatNumber, :email, :mobile,"
                  + " :preferredLanguage, :registrationStep, :status, :statusReason,"
                  + " :verificationStatus, :verificationMethod, :verifiedAt, :lastApplied, :name,"
                  + " :description, :descriptionLanguage, :industryCode, :companySizeCode,"
                  + " :governorate, :locality, :addressLine, :website, :logo, :registeredAt, 0)");
      bind(spec, employer).update();
      writeChildren(employer, Set.of());
      journal(employer);
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  @Override
  public Result<Void> save(Employer employer) {
    try {
      var spec =
          jdbc.sql(
              "UPDATE employer.employer SET company_id = :companyId,"
                  + " registration_number = :registrationNumber, vat_number = :vatNumber,"
                  + " email = :email, mobile = :mobile, preferred_language = :preferredLanguage,"
                  + " registration_step = :registrationStep, status = :status,"
                  + " status_reason = :statusReason, verification_status = :verificationStatus,"
                  + " verification_method = :verificationMethod, verified_at = :verifiedAt,"
                  + " last_applied_verification_request_id = :lastApplied, name = :name,"
                  + " description = :description, description_language = :descriptionLanguage,"
                  + " industry_code = :industryCode, company_size_code = :companySizeCode,"
                  + " governorate = :governorate, locality = :locality,"
                  + " address_line = :addressLine, website = :website, logo_document_id = :logo,"
                  + " registered_at = :registeredAt, version = version + 1"
                  + " WHERE id = :id AND version = :version");
      int updated = bind(spec, employer).param("version", employer.version()).update();
      if (updated == 0) {
        throw new OptimisticLockingFailureException(
            "Employer " + employer.id().value().toString() + " was changed concurrently");
      }
      Set<UUID> existingMembers =
          new HashSet<>(
              jdbc.sql(
                      "SELECT user_account_id FROM employer.employer_membership"
                          + " WHERE employer_id = :e")
                  .param("e", employer.id().value())
                  .query(UUID.class)
                  .list());
      jdbc.sql("DELETE FROM employer.company_image WHERE employer_id = :e")
          .param("e", employer.id().value())
          .update();
      jdbc.sql("DELETE FROM employer.company_document WHERE employer_id = :e")
          .param("e", employer.id().value())
          .update();
      Set<UUID> current = new HashSet<>();
      employer.members().forEach(m -> current.add(m.userAccountId().value()));
      for (UUID gone : existingMembers) {
        if (!current.contains(gone)) {
          jdbc.sql("DELETE FROM employer.employer_membership WHERE user_account_id = :u")
              .param("u", gone)
              .update();
        }
      }
      writeChildren(employer, existingMembers);
      journal(employer);
      return Result.success();
    } catch (DataIntegrityViolationException ex) {
      return ConstraintViolations.map(ex).<Result<Void>>map(Result::failure).orElseThrow(() -> ex);
    }
  }

  private void writeChildren(Employer employer, Set<UUID> existingMembers) {
    UUID id = employer.id().value();
    List<DocumentId> images = employer.images();
    for (int i = 0; i < images.size(); i++) {
      jdbc.sql(
              "INSERT INTO employer.company_image (employer_id, position, document_id)"
                  + " VALUES (:e, :p, :d)")
          .param("e", id)
          .param("p", i)
          .param("d", images.get(i).value())
          .update();
    }
    for (CompanyDocument d : employer.documents()) {
      jdbc.sql(
              "INSERT INTO employer.company_document"
                  + " (document_id, employer_id, type, display_name, uploaded_at)"
                  + " VALUES (:d, :e, :t, :n, :at)")
          .param("d", d.documentId().value())
          .param("e", id)
          .param("t", d.type().name())
          .param("n", d.displayName())
          .param("at", Timestamp.from(d.uploadedAt()))
          .update();
    }
    for (EmployerMembership m : employer.members()) {
      if (existingMembers.contains(m.userAccountId().value())) {
        jdbc.sql(
                "UPDATE employer.employer_membership SET role = :r"
                    + " WHERE user_account_id = :u AND employer_id = :e")
            .param("r", m.role().name())
            .param("u", m.userAccountId().value())
            .param("e", id)
            .update();
      } else {
        jdbc.sql(
                "INSERT INTO employer.employer_membership"
                    + " (user_account_id, employer_id, role, added_at) VALUES (:u, :e, :r, :at)")
            .param("u", m.userAccountId().value())
            .param("e", id)
            .param("r", m.role().name())
            .param("at", Timestamp.from(m.addedAt()))
            .update();
      }
    }
  }

  /** membership_change rows from the pending MemberAdded / MemberRemoved events. */
  private void journal(Employer employer) {
    for (DomainEvent event : employer.domainEvents()) {
      if (event instanceof EmployerEvent.MemberAdded a) {
        change(
            a.employerId(),
            a.userAccountId(),
            "ADDED",
            a.role(),
            a.actingUserAccountId(),
            a.occurredAt());
      } else if (event instanceof EmployerEvent.MemberRemoved r) {
        change(
            r.employerId(),
            r.userAccountId(),
            "REMOVED",
            r.role(),
            r.actingUserAccountId(),
            r.occurredAt());
      }
    }
  }

  private void change(
      EmployerId employerId,
      UserAccountId user,
      String change,
      MembershipRole role,
      UserAccountId acting,
      Instant at) {
    jdbc.sql(
            "INSERT INTO employer.membership_change (employer_id, user_account_id, change, role,"
                + " acting_user_account_id, occurred_at) VALUES (:e, :u, :c, :r, :a, :at)")
        .param("e", employerId.value())
        .param("u", user.value())
        .param("c", change)
        .param("r", role.name())
        .param("a", acting == null ? null : acting.value())
        .param("at", Timestamp.from(at))
        .update();
  }

  private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec spec, Employer e) {
    CompanyIdentity identity = e.companyIdentity();
    CompanyProfile p = e.profile();
    return spec.param("id", e.id().value())
        .param("companyId", identity.companyId().value())
        .param(
            "registrationNumber",
            identity.registrationNumber() == null ? null : identity.registrationNumber().value())
        .param("vatNumber", identity.vatNumber() == null ? null : identity.vatNumber().value())
        .param("email", e.contact().email().value())
        .param("mobile", e.contact().mobile().value())
        .param("preferredLanguage", code(e.preferredLanguage()))
        .param("registrationStep", e.registrationStep().name())
        .param("status", e.status().name())
        .param("statusReason", e.state().statusReason())
        .param("verificationStatus", e.verificationStatus().name())
        .param(
            "verificationMethod",
            e.verificationMethod() == null ? null : e.verificationMethod().name())
        .param("verifiedAt", timestamp(e.verifiedAt()))
        .param(
            "lastApplied",
            e.lastAppliedVerificationRequestId() == null
                ? null
                : e.lastAppliedVerificationRequestId().value())
        .param("name", p.name())
        .param("description", p.description() == null ? null : p.description().text())
        .param(
            "descriptionLanguage",
            p.description() == null ? null : code(p.description().language()))
        .param("industryCode", p.industryCode())
        .param("companySizeCode", p.companySizeCode())
        .param("governorate", p.address() == null ? null : p.address().governorate())
        .param("locality", p.address() == null ? null : p.address().locality())
        .param("addressLine", p.address() == null ? null : p.address().line())
        .param("website", p.website() == null ? null : p.website().toString())
        .param("logo", e.logo() == null ? null : e.logo().value())
        .param("registeredAt", Timestamp.from(e.registeredAt()));
  }

  // ------------------------------------------------------------------ helpers

  private static <T> T optional(String raw, java.util.function.Function<String, Result<T>> parse) {
    return raw == null ? null : parse.apply(raw).value();
  }

  static String code(Language language) {
    return language.name().toLowerCase(Locale.ROOT);
  }

  static Language language(String code) {
    return code == null ? null : Language.valueOf(code.toUpperCase(Locale.ROOT));
  }

  static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }

  static Timestamp timestamp(Instant i) {
    return i == null ? null : Timestamp.from(i);
  }
}
