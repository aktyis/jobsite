package org.jobsite.notification.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.TemplateView;

/** Every template version (UC4, ADMIN). */
public record ListTemplates(Actor actor) implements Query<List<TemplateView>> {}
