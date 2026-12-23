package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Code review S5(a), N-4. */
@Tag("BC-03")
class FileSystemBlobStorageTest {

  private static final StorageKey KEY =
      new StorageKey(
          "JOB_SEEKER/00000000-0000-4000-a000-000000000001/00000000-0000-4000-a000-000000000002");

  @TempDir Path root;

  private static InputStream bytes(String s) {
    return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("put, get and delete round-trip; delete is idempotent; missing blob is NOT_FOUND")
  void roundTrip() throws IOException {
    FileSystemBlobStorage store = new FileSystemBlobStorage(root);

    assertThat(store.put(KEY, bytes("hello"), 5, "text/plain").isSuccess()).isTrue();
    try (InputStream in = store.get(KEY).value()) {
      assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("hello");
    }
    assertThat(store.delete(KEY).isSuccess()).isTrue();
    assertThat(store.delete(KEY).isSuccess()).isTrue();
    assertThat(store.get(KEY).error().code()).isEqualTo("DOCUMENT_LANGUAGE_BLOB_MISSING");
  }

  @Test
  @DisplayName("N-4: at most sizeBytes are written; a short stream fails without leaving a file")
  void sizeBytes() throws IOException {
    FileSystemBlobStorage store = new FileSystemBlobStorage(root);

    assertThat(store.put(KEY, bytes("hello world"), 5, "text/plain").isSuccess()).isTrue();
    assertThat(Files.readString(store.resolve(KEY))).isEqualTo("hello");

    StorageKey other = new StorageKey("JOB_SEEKER/x/short");
    assertThat(store.put(other, bytes("abc"), 10, "text/plain").error().code())
        .isEqualTo(DocumentLanguageErrors.STORAGE_UNAVAILABLE);
    assertThat(Files.exists(store.resolve(other))).isFalse();
    try (var files = Files.list(store.resolve(other).getParent())) {
      assertThat(files).as("no temp file left").isEmpty();
    }
  }

  @Test
  @DisplayName("S5(a): keys escaping the root (../, absolute, the root itself) are refused")
  void traversal() {
    FileSystemBlobStorage store = new FileSystemBlobStorage(root);

    for (String evil : new String[] {"../escape", "a/../../escape", "/etc/passwd", ".", "a/.."}) {
      assertThatThrownBy(() -> store.resolve(new StorageKey(evil)))
          .as(evil)
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThat(store.resolve(new StorageKey("a/b")))
        .isEqualTo(root.toAbsolutePath().resolve("a/b"));
  }
}
