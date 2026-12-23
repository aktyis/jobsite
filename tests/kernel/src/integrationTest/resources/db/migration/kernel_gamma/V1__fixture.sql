-- tests/kernel fixture module "kernel-gamma" (command target and/or subscriber).
CREATE TABLE item (
  id      uuid         PRIMARY KEY,
  label   varchar(100) NOT NULL,
  version bigint       NOT NULL DEFAULT 0
);

-- One row per committed handler invocation (rolled back together with the inbox transaction).
CREATE TABLE handled (
  seq          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id     uuid         NOT NULL,
  handler_name varchar(200) NOT NULL,
  aggregate_id varchar(200) NOT NULL,
  step         int          NOT NULL
);
