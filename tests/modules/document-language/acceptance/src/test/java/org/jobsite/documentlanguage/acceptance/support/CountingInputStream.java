package org.jobsite.documentlanguage.acceptance.support;

import java.io.InputStream;

/**
 * A generated stream of {@code size} bytes (the given header, then filler) that never holds the
 * whole content in memory and counts the bytes handed out. It supports mark/reset over its header
 * only when wrapped by the code under test; on its own it is a plain one-way stream, like a servlet
 * upload stream.
 */
public final class CountingInputStream extends InputStream {

  private final byte[] header;
  private final long size;
  private long position;

  CountingInputStream(byte[] header, long size) {
    this.header = header.clone();
    this.size = size;
  }

  /** Number of bytes read so far. */
  public long bytesRead() {
    return position;
  }

  @Override
  public int read() {
    if (position >= size) {
      return -1;
    }
    int b = position < header.length ? header[(int) position] & 0xFF : 'x';
    position++;
    return b;
  }

  @Override
  public int read(byte[] buffer, int offset, int length) {
    if (length == 0) {
      return 0;
    }
    if (position >= size) {
      return -1;
    }
    int n = (int) Math.min(length, size - position);
    for (int i = 0; i < n; i++) {
      buffer[offset + i] = (byte) read();
    }
    return n;
  }

  @Override
  public int available() {
    return 0;
  }
}
