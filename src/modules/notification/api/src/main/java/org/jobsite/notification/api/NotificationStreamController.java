package org.jobsite.notification.api;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.api.dto.UnreadCountResponse;
import org.jobsite.notification.application.InAppNotificationHub;
import org.jobsite.notification.application.query.CountUnread;
import org.jobsite.notification.application.query.GetNotificationView;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.InAppNotificationView;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Live stream of the signed-in user's in-app items (package section 12): event {@code notification}
 * with the item and event {@code unread-count} after every change. Items are rendered on a bounded
 * executor of their own, after the commit; a user holds at most a few connections (the oldest is
 * closed), a connection times out and gets a heartbeat comment.
 */
@RestController
@RequestMapping("/api/v1/notifications/stream")
public class NotificationStreamController implements InAppNotificationHub.Listener, DisposableBean {

  private static final System.Logger LOG =
      System.getLogger(NotificationStreamController.class.getName());

  private record Connection(SseEmitter emitter, Language language) {}

  private final InAppNotificationHub hub;
  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final Duration timeout;
  private final int maxConnections;
  private final Map<UserAccountId, List<Connection>> connections = new ConcurrentHashMap<>();
  private final ThreadPoolExecutor renderer =
      new ThreadPoolExecutor(
          1,
          2,
          30,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(1000),
          r -> {
            Thread t = new Thread(r, "notification-sse");
            t.setDaemon(true);
            return t;
          },
          new ThreadPoolExecutor.DiscardPolicy());
  private final ScheduledExecutorService heartbeat =
      Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "notification-sse-heartbeat");
        t.setDaemon(true);
        return t;
      });

  @SuppressWarnings("this-escape")
  public NotificationStreamController(
      InAppNotificationHub hub,
      QueryBus queries,
      CurrentUser currentUser,
      @Value("${jobsite.notification.sse.timeout:PT30M}") Duration timeout,
      @Value("${jobsite.notification.sse.max-connections-per-user:5}") int maxConnections,
      @Value("${jobsite.notification.sse.heartbeat:PT25S}") Duration heartbeatEvery) {
    this.hub = Objects.requireNonNull(hub, "hub");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.timeout = Objects.requireNonNull(timeout, "timeout");
    this.maxConnections = Math.max(1, maxConnections);
    hub.register(this);
    long period = Math.max(1000, heartbeatEvery.toMillis());
    var unused =
        heartbeat.scheduleWithFixedDelay(this::beat, period, period, TimeUnit.MILLISECONDS);
  }

  @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @PreAuthorize("isAuthenticated()")
  public SseEmitter stream(
      @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
    UserAccountId user = currentUser.actor().userAccountId();
    SseEmitter emitter = new SseEmitter(timeout.toMillis());
    Connection connection = new Connection(emitter, Languages.fromHeader(acceptLanguage));
    List<Connection> mine = connections.computeIfAbsent(user, u -> new CopyOnWriteArrayList<>());
    mine.add(connection);
    Runnable remove =
        () -> {
          mine.remove(connection);
          if (mine.isEmpty()) {
            connections.remove(user, mine);
          }
        };
    emitter.onCompletion(remove);
    emitter.onTimeout(emitter::complete);
    emitter.onError(e -> remove.run());
    while (mine.size() > maxConnections) {
      Connection oldest = mine.remove(0);
      oldest.emitter().complete();
    }
    return emitter;
  }

  // ------------------------------------------------------------------ hub listener

  @Override
  public void created(UserAccountId user, InAppNotificationId id) {
    if (!connections.containsKey(user)) {
      return;
    }
    try {
      renderer.execute(() -> pushCreated(user, id));
    } catch (RejectedExecutionException e) {
      LOG.log(System.Logger.Level.WARNING, "stream push dropped");
    }
  }

  @Override
  public void changed(UserAccountId user) {
    if (!connections.containsKey(user)) {
      return;
    }
    try {
      renderer.execute(() -> pushCount(user));
    } catch (RejectedExecutionException e) {
      LOG.log(System.Logger.Level.WARNING, "stream push dropped");
    }
  }

  private void pushCreated(UserAccountId user, InAppNotificationId id) {
    List<Connection> mine = connections.get(user);
    if (mine == null) {
      return;
    }
    for (Connection c : new ArrayList<>(mine)) {
      Result<InAppNotificationView> view =
          queries.ask(new GetNotificationView(user, id, c.language()));
      if (view.isSuccess()) {
        send(
            mine,
            c,
            SseEmitter.event().name("notification").data(view.value(), MediaType.APPLICATION_JSON));
      }
    }
    pushCount(user);
  }

  private void pushCount(UserAccountId user) {
    List<Connection> mine = connections.get(user);
    if (mine == null) {
      return;
    }
    Result<Long> count = queries.ask(new CountUnread(Actor.user(user, Set.of(), false)));
    if (count.isFailure()) {
      return;
    }
    for (Connection c : new ArrayList<>(mine)) {
      send(
          mine,
          c,
          SseEmitter.event()
              .name("unread-count")
              .data(new UnreadCountResponse(count.value()), MediaType.APPLICATION_JSON));
    }
  }

  private void beat() {
    for (List<Connection> mine : connections.values()) {
      for (Connection c : new ArrayList<>(mine)) {
        send(mine, c, SseEmitter.event().comment("heartbeat"));
      }
    }
  }

  private static void send(List<Connection> mine, Connection c, SseEmitter.SseEventBuilder event) {
    try {
      c.emitter().send(event);
    } catch (IOException | IllegalStateException e) {
      mine.remove(c);
      c.emitter().completeWithError(e);
    }
  }

  @Override
  public void destroy() {
    hub.unregister(this);
    heartbeat.shutdownNow();
    renderer.shutdownNow();
    connections.values().forEach(list -> list.forEach(c -> c.emitter().complete()));
    connections.clear();
  }
}
