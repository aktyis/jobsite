-- BC-14 system settings (package section 5.2, section 11, G-XQ-15). The 17 identity-access.* rows
-- carry the same defaults as BC-01 V3__seed_security_settings.sql; BC-14 is the admin-editable
-- source and publishes #39 SystemSettingChanged. updated_at = now() is only the seed time.
CREATE TABLE back_office.system_setting (
  setting_key    varchar(100) NOT NULL,
  value_type     varchar(16)  NOT NULL,
  value          text         NOT NULL,
  min_value      numeric,
  max_value      numeric,
  allowed_values text[],
  description_ar text         NOT NULL,
  description_en text         NOT NULL,
  updated_at     timestamptz  NOT NULL,
  updated_by     uuid,
  version        bigint       NOT NULL DEFAULT 0,
  CONSTRAINT pk_system_setting PRIMARY KEY (setting_key)
);

CREATE TABLE back_office.system_setting_change (
  id          uuid         NOT NULL,
  setting_key varchar(100) NOT NULL,
  old_value   text         NOT NULL,
  new_value   text         NOT NULL,
  changed_by  uuid         NOT NULL,
  reason      varchar(1000),
  at          timestamptz  NOT NULL,
  CONSTRAINT pk_system_setting_change PRIMARY KEY (id),
  CONSTRAINT fk_setting_change_key FOREIGN KEY (setting_key)
    REFERENCES back_office.system_setting (setting_key)
);

CREATE INDEX ix_setting_change_key_at
  ON back_office.system_setting_change (setting_key, at DESC);

INSERT INTO back_office.system_setting
  (setting_key, value_type, value, min_value, max_value, description_ar, description_en, updated_at)
VALUES
  ('identity-access.password-min-length', 'INTEGER', '8', '8', '64', 'الحد الأدنى لطول كلمة المرور', 'Minimum password length', now()),
  ('identity-access.password-require-upper', 'BOOLEAN', 'true', NULL, NULL, 'اشتراط حرف كبير في كلمة المرور', 'Require an upper-case letter in passwords', now()),
  ('identity-access.password-require-lower', 'BOOLEAN', 'true', NULL, NULL, 'اشتراط حرف صغير في كلمة المرور', 'Require a lower-case letter in passwords', now()),
  ('identity-access.password-require-digit', 'BOOLEAN', 'true', NULL, NULL, 'اشتراط رقم في كلمة المرور', 'Require a digit in passwords', now()),
  ('identity-access.password-require-symbol', 'BOOLEAN', 'false', NULL, NULL, 'اشتراط رمز في كلمة المرور', 'Require a symbol in passwords', now()),
  ('identity-access.lockout-max-failed-attempts', 'INTEGER', '5', '3', '20', 'عدد محاولات الدخول الفاشلة قبل القفل', 'Failed login attempts before lockout', now()),
  ('identity-access.lockout-duration-minutes', 'INTEGER', '15', '1', '1440', 'مدة قفل الحساب بالدقائق', 'Account lockout duration in minutes', now()),
  ('identity-access.otp-expiry-minutes', 'INTEGER', '5', '1', '30', 'مدة صلاحية رمز التحقق بالدقائق', 'One-time code validity in minutes', now()),
  ('identity-access.otp-max-attempts', 'INTEGER', '5', '1', '10', 'أقصى عدد لمحاولات إدخال رمز التحقق', 'Maximum one-time code entry attempts', now()),
  ('identity-access.otp-resend-min-interval-seconds', 'INTEGER', '60', '30', '600', 'أقل فترة بين إعادة إرسال الرمز بالثواني', 'Minimum seconds between code resends', now()),
  ('identity-access.otp-max-resends-per-hour', 'INTEGER', '5', '1', '20', 'أقصى عدد لإعادة إرسال الرمز في الساعة', 'Maximum code resends per hour', now()),
  ('identity-access.reset-code-expiry-minutes', 'INTEGER', '10', '5', '60', 'مدة صلاحية رمز إعادة التعيين بالدقائق', 'Password reset code validity in minutes', now()),
  ('identity-access.email-link-expiry-hours', 'INTEGER', '24', '1', '168', 'مدة صلاحية رابط البريد بالساعات', 'Email link validity in hours', now()),
  ('identity-access.session-timeout-minutes', 'INTEGER', '30', '5', '240', 'مدة خمول الجلسة بالدقائق', 'Session inactivity timeout in minutes', now()),
  ('identity-access.session-warning-seconds', 'INTEGER', '120', '30', '600', 'التنبيه قبل انتهاء الجلسة بالثواني', 'Session expiry warning in seconds', now()),
  ('identity-access.deletion-contact-grace-minutes', 'INTEGER', '60', '0', '1440', 'مهلة الاتصال قبل حذف الحساب بالدقائق', 'Grace period before account deletion contact in minutes', now()),
  ('identity-access.access-log-retention-days', 'INTEGER', '365', '30', '3650', 'مدة الاحتفاظ بسجل الدخول بالأيام', 'Access log retention in days', now()),
  ('cv-job-analysis.low-confidence-threshold', 'INTEGER', '70', '0', '100', 'حد الثقة المنخفضة في تحليل السيرة الذاتية', 'CV analysis low-confidence threshold', now());
