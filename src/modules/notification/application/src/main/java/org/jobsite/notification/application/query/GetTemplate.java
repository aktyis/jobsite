package org.jobsite.notification.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TemplateView;

/** All versions of one template key (UC4, ADMIN). */
public record GetTemplate(Actor actor, TemplateKey key) implements Query<List<TemplateView>> {}
