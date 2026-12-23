package org.jobsite.notification.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;

/** In-memory templates, unique by (key, channel, language) like {@code uq_template}. */
public final class InMemoryNotificationTemplateRepository
    extends MapStore<UUID, NotificationTemplate> implements NotificationTemplateRepository {

  @Override
  public Optional<NotificationTemplate> find(TemplateKey key, Channel channel, Language language) {
    return rows.values().stream()
        .filter(t -> t.key().equals(key) && t.channel() == channel && t.language() == language)
        .findFirst();
  }

  @Override
  public List<NotificationTemplate> findByKey(TemplateKey key) {
    return rows.values().stream().filter(t -> t.key().equals(key)).toList();
  }

  @Override
  public List<NotificationTemplate> findAll() {
    return new ArrayList<>(rows.values());
  }

  @Override
  public void save(NotificationTemplate template) {
    rows.put(template.id().value(), template);
    countSave();
  }

  // ---- test access

  public void remove(TemplateKey key, Channel channel, Language language) {
    find(key, channel, language).ifPresent(t -> rows.remove(t.id().value()));
  }

  public int size() {
    return rows.size();
  }
}
