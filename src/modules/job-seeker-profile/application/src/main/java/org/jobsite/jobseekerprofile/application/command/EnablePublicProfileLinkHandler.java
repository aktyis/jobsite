package org.jobsite.jobseekerprofile.application.command;

import java.net.URI;
import java.time.Clock;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.PublicProfileLink;
import org.jobsite.jobseekerprofile.domain.port.PublicLinkTokenGenerator;

/** Handles {@link EnablePublicProfileLinkCommand}. */
public final class EnablePublicProfileLinkHandler
    implements CommandHandler<EnablePublicProfileLinkCommand, PublicProfileLinkDto> {

  private final Seekers seekers;
  private final PublicLinkTokenGenerator tokens;
  private final URI baseUrl;
  private final Clock clock;

  public EnablePublicProfileLinkHandler(
      Seekers seekers, PublicLinkTokenGenerator tokens, URI baseUrl, Clock clock) {
    this.seekers = seekers;
    this.tokens = tokens;
    this.baseUrl = baseUrl;
    this.clock = clock;
  }

  @Override
  public Class<EnablePublicProfileLinkCommand> commandType() {
    return EnablePublicProfileLinkCommand.class;
  }

  @Override
  public Result<PublicProfileLinkDto> handle(EnablePublicProfileLinkCommand c) {
    Set<PublicField> fields = c.publicFields() == null ? Set.of() : c.publicFields();
    return seekers
        .change(
            c.jobSeekerId(),
            s -> {
              Result<Void> state = s.checkEditable();
              if (state.isFailure()) {
                return Result.<PublicProfileLink>failure(state.error());
              }
              return s.enablePublicLink(tokens.newToken(), fields, clock.instant());
            })
        .map(link -> {
          URI url = publicUrl(baseUrl, link.token());
          return new PublicProfileLinkDto(link.token(), url, url.toString());
        });
  }

  /** {@code <base>/public-profiles/<token>}. */
  public static URI publicUrl(URI base, String token) {
    String b = base.toString();
    if (b.endsWith("/")) {
      b = b.substring(0, b.length() - 1);
    }
    return URI.create(b + "/public-profiles/" + token);
  }
}
