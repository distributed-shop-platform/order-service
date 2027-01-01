CREATE TABLE inbox_message (
    message_id   uuid PRIMARY KEY,
    processed_at timestamptz NOT NULL
);
