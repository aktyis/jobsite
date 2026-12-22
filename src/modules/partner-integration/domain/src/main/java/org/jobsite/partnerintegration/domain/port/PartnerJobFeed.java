package org.jobsite.partnerintegration.domain.port;

import java.util.stream.Stream;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;

/** Inbound port: the rows of a partner file (package §7). */
public interface PartnerJobFeed {

  /**
   * The data rows of {@code source} in file order, numbered from 1 (header excluded).
   *
   * @throws FeedUnreadableException if the content cannot be read
   */
  Stream<RawPartnerJob> read(FeedSource source);
}
