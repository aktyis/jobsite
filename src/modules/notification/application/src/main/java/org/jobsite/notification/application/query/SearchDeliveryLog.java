package org.jobsite.notification.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryLogView;

/** The admin delivery log (UC4, ADMIN). */
public record SearchDeliveryLog(Actor actor, DeliveryFilter filter, int page, int size)
    implements Query<Page<DeliveryLogView>> {}
