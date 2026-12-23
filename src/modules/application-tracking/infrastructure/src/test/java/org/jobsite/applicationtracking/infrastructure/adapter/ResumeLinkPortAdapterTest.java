package org.jobsite.applicationtracking.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.junit.jupiter.api.Test;

class ResumeLinkPortAdapterTest {

  private final DocumentStore store = mock(DocumentStore.class);
  private final ResumeLinkPortAdapter adapter =
      new ResumeLinkPortAdapter(Beans.provider(DocumentStore.class, store));
  private final DocumentId doc = new DocumentId(UUID.randomUUID());
  private final Duration ttl = Duration.ofMinutes(5);

  @Test
  void aSignedUrlIsReturned() {
    URI url = URI.create("https://files.example/cv?sig=1");
    when(store.signedUrl(doc, ttl))
        .thenReturn(Result.success(new SignedUrlView(url, Instant.now().plus(ttl))));

    assertThat(adapter.signedUrl(doc, ttl)).contains(url);
  }

  @Test
  void aDeletedCvIsEmpty() {
    when(store.signedUrl(doc, ttl))
        .thenReturn(Result.failure(Error.notFound("DOCUMENT_LANGUAGE_NOT_FOUND", "gone")));

    assertThat(adapter.signedUrl(doc, ttl)).isEmpty();
  }

  @Test
  void anotherFailureIsEmptyToo() {
    when(store.signedUrl(doc, ttl))
        .thenReturn(Result.failure(Error.unavailable("DOCUMENT_LANGUAGE_STORAGE_DOWN", "down")));

    assertThat(adapter.signedUrl(doc, ttl)).isEmpty();
  }

  @Test
  void aThrowingStoreIsEmpty() {
    when(store.signedUrl(doc, ttl)).thenThrow(new IllegalStateException("down"));

    assertThat(adapter.signedUrl(doc, ttl)).isEmpty();
  }
}
