package org.jobsite.notification.domain.repository;

import java.util.List;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryFilter;

/** The admin delivery log, newest first (a list and a count: the domain does not see Page). */
public interface DeliveryLogReadRepository {

  List<Delivery> search(DeliveryFilter filter, int page, int size);

  long count(DeliveryFilter filter);
}
