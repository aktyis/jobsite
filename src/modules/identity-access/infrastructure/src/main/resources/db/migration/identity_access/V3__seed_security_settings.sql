-- Local defaults of the identity-access.* security settings (package §11, G-XQ-15). BC-14 is the
-- admin-editable source (#39 SystemSettingChanged); source_event_id stays NULL for seeds.
INSERT INTO security_setting (setting_key, setting_value, updated_at, source_event_id) VALUES
  ('identity-access.password-min-length', '8', now(), NULL),
  ('identity-access.password-require-upper', 'true', now(), NULL),
  ('identity-access.password-require-lower', 'true', now(), NULL),
  ('identity-access.password-require-digit', 'true', now(), NULL),
  ('identity-access.password-require-symbol', 'false', now(), NULL),
  ('identity-access.lockout-max-failed-attempts', '5', now(), NULL),
  ('identity-access.lockout-duration-minutes', '15', now(), NULL),
  ('identity-access.otp-expiry-minutes', '5', now(), NULL),
  ('identity-access.otp-max-attempts', '5', now(), NULL),
  ('identity-access.otp-resend-min-interval-seconds', '60', now(), NULL),
  ('identity-access.otp-max-resends-per-hour', '5', now(), NULL),
  ('identity-access.reset-code-expiry-minutes', '10', now(), NULL),
  ('identity-access.email-link-expiry-hours', '24', now(), NULL),
  ('identity-access.session-timeout-minutes', '30', now(), NULL),
  ('identity-access.session-warning-seconds', '120', now(), NULL),
  ('identity-access.deletion-contact-grace-minutes', '60', now(), NULL),
  ('identity-access.access-log-retention-days', '365', now(), NULL);
