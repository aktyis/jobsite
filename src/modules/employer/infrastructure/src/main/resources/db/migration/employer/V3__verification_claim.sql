-- Q-BC05-P03: the worker leases AUTO_CHECK_PENDING requests before the registry call.
ALTER TABLE verification_request ADD COLUMN claimed_until timestamptz;
