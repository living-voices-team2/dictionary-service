CREATE TABLE dictionary_entry (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    word VARCHAR(255) NOT NULL CHECK (btrim(word) <> ''),
    translation TEXT NOT NULL CHECK (btrim(translation) <> ''),
    recording_id BIGINT NOT NULL CHECK (recording_id > 0),
    transcription_id BIGINT NOT NULL CHECK (transcription_id > 0),
    dictionary_user_id TEXT NOT NULL
);
