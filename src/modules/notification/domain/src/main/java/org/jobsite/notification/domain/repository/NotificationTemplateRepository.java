package org.jobsite.notification.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateKey;

/** Templates, unique by (key, channel, language). */
public interface NotificationTemplateRepository {

  Optional<NotificationTemplate> find(TemplateKey key, Channel channel, Language language);

  List<NotificationTemplate> findByKey(TemplateKey key);

  List<NotificationTemplate> findAll();

  void save(NotificationTemplate template);
}
