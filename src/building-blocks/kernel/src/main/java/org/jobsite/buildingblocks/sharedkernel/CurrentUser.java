package org.jobsite.buildingblocks.sharedkernel;

/**
 * The caller of the current request (Foundations §5.2, §8.2). Implemented once, in
 * building-blocks-infrastructure over Spring Security ({@code SpringSecurityCurrentUser}); no
 * module provides its own implementation (ArchUnit R25). Controllers call it and pass the {@link
 * Actor} into commands and queries; the application layer never touches Spring Security.
 */
public interface CurrentUser {

  /**
   * The current caller: a user, or {@link Actor#guest()} for anonymous requests and threads without
   * authentication. Only controllers call this; handlers take the {@code Actor} from the command or
   * query record (§8.2 item 3), and event handlers run as {@link Actor#system()}.
   */
  Actor actor();
}
