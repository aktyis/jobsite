package org.jobsite.identityaccess.application;

import java.net.URI;
import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.domain.port.SecretHasher;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.jobsite.identityaccess.domain.repository.UserAccountRepository;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;

/** Everything the BC-01 handlers need (seam TS-1). */
public record IdentityAccessDependencies(
    UserAccountRepository accounts,
    OtpChallengeRepository otpChallenges,
    UserSessionRepository sessions,
    MfaEnrollmentTicketRepository mfaEnrollmentTickets,
    AccessLogRepository accessLog,
    SecuritySettingRepository securitySettings,
    ExternalIdentityProvider externalIdentityProvider,
    IdentityMessageSender messageSender,
    OtpCodeGenerator otpCodeGenerator,
    SecretHasher secretHasher,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    MessageContextHolder messageContext,
    URI publicBaseUrl) {

  public IdentityAccessDependencies {
    Objects.requireNonNull(accounts, "accounts");
    Objects.requireNonNull(otpChallenges, "otpChallenges");
    Objects.requireNonNull(sessions, "sessions");
    Objects.requireNonNull(mfaEnrollmentTickets, "mfaEnrollmentTickets");
    Objects.requireNonNull(accessLog, "accessLog");
    Objects.requireNonNull(securitySettings, "securitySettings");
    Objects.requireNonNull(externalIdentityProvider, "externalIdentityProvider");
    Objects.requireNonNull(messageSender, "messageSender");
    Objects.requireNonNull(otpCodeGenerator, "otpCodeGenerator");
    Objects.requireNonNull(secretHasher, "secretHasher");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(messageContext, "messageContext");
    Objects.requireNonNull(publicBaseUrl, "publicBaseUrl");
  }
}
