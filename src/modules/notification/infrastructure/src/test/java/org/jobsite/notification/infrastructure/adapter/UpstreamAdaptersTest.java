package org.jobsite.notification.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * The three read adapters: mapping, empty answers and outages (UNAVAILABLE, never an exception).
 */
class UpstreamAdaptersTest {

  private static <T> ObjectProvider<T> provider(Class<T> type, T bean) {
    DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
    factory.registerSingleton("bean", bean);
    return factory.getBeanProvider(type);
  }

  private static final UserAccountId USER = new UserAccountId(UUID.randomUUID());

  @Test
  void contactIsMapped() {
    ContactLookup lookup = mock(ContactLookup.class);
    when(lookup.findContact(USER))
        .thenReturn(
            Optional.of(
                new ContactDetails(USER, "a@b.com", true, "+966500000000", false, Language.EN)));
    var result = new ContactLookupAdapter(provider(ContactLookup.class, lookup)).find(USER);
    var contact = result.value().orElseThrow();
    assertThat(contact.email()).isEqualTo("a@b.com");
    assertThat(contact.emailVerified()).isTrue();
    assertThat(contact.mobile()).isEqualTo("+966500000000");
    assertThat(contact.mobileVerified()).isFalse();
    assertThat(contact.preferredLanguage()).isEqualTo(Language.EN);
    assertThat(contact.id()).isEqualTo(USER);
  }

  @Test
  void unknownContactIsEmptyAndOutageIsUnavailable() {
    ContactLookup lookup = mock(ContactLookup.class);
    when(lookup.findContact(USER)).thenReturn(Optional.empty());
    assertThat(new ContactLookupAdapter(provider(ContactLookup.class, lookup)).find(USER).value())
        .isEmpty();
    when(lookup.findContact(USER)).thenThrow(new IllegalStateException("down"));
    var failed = new ContactLookupAdapter(provider(ContactLookup.class, lookup)).find(USER);
    assertThat(failed.isFailure()).isTrue();
    assertThat(failed.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  void membersAreListedAndOutageIsUnavailable() {
    EmployerMembershipReader reader = mock(EmployerMembershipReader.class);
    EmployerId employer = new EmployerId(UUID.randomUUID());
    when(reader.memberUserAccountIds(employer)).thenReturn(List.of(USER));
    var adapter = new EmployerRecipientsAdapter(provider(EmployerMembershipReader.class, reader));
    assertThat(adapter.memberAccounts(employer).value()).containsExactly(USER);
    when(reader.memberUserAccountIds(employer)).thenThrow(new IllegalStateException("down"));
    var failed = adapter.memberAccounts(employer);
    assertThat(failed.isFailure()).isTrue();
    assertThat(failed.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  private static JobPostingView view(JobPostingId id, EmployerId employer, String language) {
    JobPostingView v = mock(JobPostingView.class);
    when(v.jobPostingId()).thenReturn(id);
    when(v.employerId()).thenReturn(employer);
    when(v.title()).thenReturn("Engineer");
    when(v.titleLanguage()).thenReturn(language);
    return v;
  }

  @Test
  void jobIsMappedWithLanguageFallback() {
    JobPostingReader reader = mock(JobPostingReader.class);
    JobPostingId id = new JobPostingId(UUID.randomUUID());
    EmployerId employer = new EmployerId(UUID.randomUUID());
    var adapter = new JobInfoAdapter(provider(JobPostingReader.class, reader));
    JobPostingView en = view(id, employer, "en");
    JobPostingView zz = view(id, employer, "zz");
    JobPostingView none = view(id, employer, null);
    when(reader.findById(id)).thenReturn(Optional.of(en));
    var info = adapter.find(id).value().orElseThrow();
    assertThat(info.id()).isEqualTo(id);
    assertThat(info.employerId()).isEqualTo(employer);
    assertThat(info.title()).isEqualTo("Engineer");
    assertThat(info.titleLanguage()).isEqualTo(Language.EN);
    when(reader.findById(id)).thenReturn(Optional.of(zz));
    assertThat(adapter.find(id).value().orElseThrow().titleLanguage()).isEqualTo(Language.AR);
    when(reader.findById(id)).thenReturn(Optional.of(none));
    assertThat(adapter.find(id).value().orElseThrow().titleLanguage()).isEqualTo(Language.AR);
  }

  @Test
  void missingJobIsEmptyAndOutageIsUnavailable() {
    JobPostingReader reader = mock(JobPostingReader.class);
    JobPostingId id = new JobPostingId(UUID.randomUUID());
    var adapter = new JobInfoAdapter(provider(JobPostingReader.class, reader));
    when(reader.findById(id)).thenReturn(Optional.empty());
    assertThat(adapter.find(id).value()).isEmpty();
    when(reader.findById(id)).thenThrow(new IllegalStateException("down"));
    assertThat(adapter.find(id).error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }
}
