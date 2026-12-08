-- S5 (code review BC-01): a re-enrollment keeps the confirmed TOTP secret active until the new one
-- is confirmed (totp_pending_enc), and an accepted TOTP time step is never accepted again
-- (totp_last_step, replay protection).
ALTER TABLE local_credential
  ADD COLUMN totp_pending_enc varchar(256) NULL,
  ADD COLUMN totp_last_step   bigint       NULL;

-- N4: INV-BC01-13 also blocks TRUNCATE of the append-only access log (statement level).
CREATE TRIGGER access_log_entry_no_truncate
  BEFORE TRUNCATE ON access_log_entry
  FOR EACH STATEMENT EXECUTE FUNCTION reject_change();
