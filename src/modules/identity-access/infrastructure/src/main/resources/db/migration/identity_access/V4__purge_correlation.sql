-- Q-BC01-P02: the SeekerDataPurged ack carries the correlation id of #8 AccountDeletionRequested.
ALTER TABLE user_account ADD COLUMN purge_correlation_id uuid NULL;
