CREATE TABLE event (
  id text PRIMARY KEY, ts timestamptz NOT NULL, dataset text NOT NULL,
  action text, outcome text, source_ip inet, user_name text, host_name text, raw text NOT NULL,
  url_path text, http_status integer, process_name text, parent_process text, destination_ip inet
);
