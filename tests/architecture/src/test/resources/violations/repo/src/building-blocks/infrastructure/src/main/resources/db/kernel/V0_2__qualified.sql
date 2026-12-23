-- R23: kernel migrations run in every schema and must stay unqualified
CREATE TABLE alpha.outbox_extra (id uuid PRIMARY KEY);
