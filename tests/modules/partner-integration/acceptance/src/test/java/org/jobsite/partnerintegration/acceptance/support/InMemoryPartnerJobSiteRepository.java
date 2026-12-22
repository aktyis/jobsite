package org.jobsite.partnerintegration.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.PartnerPage;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/**
 * Fake {@link PartnerJobSiteRepository} (Foundations §10.3): a map by id that mirrors the database
 * guards of package §11 ({@code uq_partner_website} on the normalized website key, {@code
 * uq_partner_contact_user}) as CONFLICT {@code Failure}s, like the JDBC repository translates them
 * (slice plan rule 3). It stores references and is NOT rolled back by a failed send.
 *
 * <p>{@link #list} sorts {@code registered_at desc, id} (Q-BC08-P20).
 *
 * <p>Concurrency hook (T-BC08-A12, T-SAGA-PartnerJobIngest-07): {@link #onLoadOnce} runs an action
 * once, on another thread, at the first {@code findById} for which the condition holds, before the
 * aggregate is returned. The other thread is outside every bus unit of the loading thread, so it
 * can send through the module's facades like a concurrent admin request.
 *
 * <p>{@code findById} returns the stored instance (no copy), so domain events still pending on it
 * stay there across calls. The per-row import handler must pull the aggregate's events on every
 * outcome, including UNCHANGED and rejected rows; otherwise a later accepted row publishes stale
 * events too (review S-1; JDBC loads a fresh instance per row and would hide this).
 */
public final class InMemoryPartnerJobSiteRepository implements PartnerJobSiteRepository {

  private record LoadHook(BooleanSupplier when, Runnable action) {}

  private final Map<PartnerId, PartnerJobSite> byId = new LinkedHashMap<>();
  private final AtomicReference<LoadHook> hook = new AtomicReference<>();

  @Override
  public Optional<PartnerJobSite> findById(PartnerId id) {
    fireHook();
    synchronized (this) {
      return Optional.ofNullable(byId.get(id));
    }
  }

  @Override
  public synchronized Optional<PartnerJobSite> findByContactUserAccountId(
      UserAccountId userAccountId) {
    return byId.values().stream()
        .filter(p -> p.contactUserAccountId().equals(userAccountId))
        .findFirst();
  }

  @Override
  public synchronized boolean existsByWebsiteKey(String uniquenessKey) {
    return byId.values().stream().anyMatch(p -> p.website().uniquenessKey().equals(uniquenessKey));
  }

  @Override
  public synchronized Result<Void> add(PartnerJobSite partner) {
    if (byId.containsKey(partner.id())) {
      throw new IllegalStateException("partner already added: " + partner.id());
    }
    if (findByContactUserAccountId(partner.contactUserAccountId()).isPresent()) {
      return Result.failure(Error.conflict(Codes.USER_ALREADY_PARTNER, "uq_partner_contact_user"));
    }
    if (existsByWebsiteKey(partner.website().uniquenessKey())) {
      return Result.failure(Error.conflict(Codes.DUPLICATE_WEBSITE, "uq_partner_website"));
    }
    byId.put(partner.id(), partner);
    return Result.success();
  }

  @Override
  public synchronized Result<Void> save(PartnerJobSite partner) {
    if (!byId.containsKey(partner.id())) {
      throw new IllegalStateException("save of a partner that was never added: " + partner.id());
    }
    byId.put(partner.id(), partner);
    return Result.success();
  }

  @Override
  public synchronized PartnerPage list(Set<PartnerStatus> statuses, int page, int size) {
    List<PartnerJobSite> matching = new ArrayList<>();
    for (PartnerJobSite p : byId.values()) {
      if (statuses == null || statuses.isEmpty() || statuses.contains(p.status())) {
        matching.add(p);
      }
    }
    matching.sort(
        Comparator.comparing(PartnerJobSite::registeredAt)
            .reversed()
            .thenComparing(p -> p.id().value()));
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return new PartnerPage(List.copyOf(matching.subList(from, to)), matching.size());
  }

  /** Arms the concurrency hook (one shot). */
  public void onLoadOnce(BooleanSupplier when, Runnable actionOnOtherThread) {
    hook.set(
        new LoadHook(Objects.requireNonNull(when), Objects.requireNonNull(actionOnOtherThread)));
  }

  /** Whether an armed hook has not fired yet. */
  public boolean hookPending() {
    return hook.get() != null;
  }

  private void fireHook() {
    LoadHook h = hook.get();
    if (h == null || !h.when().getAsBoolean() || !hook.compareAndSet(h, null)) {
      return;
    }
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Thread other =
        new Thread(
            () -> {
              try {
                h.action().run();
              } catch (Throwable t) {
                failure.set(t);
              }
            },
            "partner-concurrent-admin");
    other.start();
    try {
      other.join();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
    if (failure.get() != null) {
      throw new AssertionError("concurrent action failed", failure.get());
    }
  }

  /** Read-back (Foundations §10.3). */
  public synchronized PartnerJobSite get(PartnerId id) {
    PartnerJobSite p = byId.get(id);
    if (p == null) {
      throw new AssertionError("no partner " + id);
    }
    return p;
  }

  public synchronized int count() {
    return byId.size();
  }
}
