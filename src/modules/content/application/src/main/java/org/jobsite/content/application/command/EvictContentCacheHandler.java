package org.jobsite.content.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Evicts every cached CMS read so the next read is fresh (AC-BC06-09). */
public final class EvictContentCacheHandler
    implements CommandHandler<EvictContentCacheCommand, Void> {

  private static final Logger LOG = System.getLogger(EvictContentCacheHandler.class.getName());

  private final Runnable evictAll;

  public EvictContentCacheHandler(Runnable evictAll) {
    this.evictAll = Objects.requireNonNull(evictAll, "evictAll");
  }

  @Override
  public Class<EvictContentCacheCommand> commandType() {
    return EvictContentCacheCommand.class;
  }

  @Override
  public Result<Void> handle(EvictContentCacheCommand c) {
    evictAll.run();
    LOG.log(Level.INFO, "content cache evicted by CMS webhook (model={0})", c.model());
    return Result.success();
  }
}
