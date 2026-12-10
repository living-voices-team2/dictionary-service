package com.livingvoices.dictionaryservice.entry;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class EntryRepository {
    private final JdbcClient jdbc;

    EntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    DictionaryEntry insert(NewEntry entry, String subject) {
        return jdbc.sql("""
                INSERT INTO dictionary_entry (word, translation, recording_id, transcription_id, dictionary_user_id)
                VALUES (?, ?, ?, ?, ?) RETURNING *
                """).params(entry.word().strip(), entry.translation().strip(), entry.recordingId(),
                        entry.transcriptionId(), subject).query(DictionaryEntry.class).single();
    }

    Optional<DictionaryEntry> find(long id) {
        return jdbc.sql("SELECT * FROM dictionary_entry WHERE id = ?")
                .param(id).query(DictionaryEntry.class).optional();
    }

    List<DictionaryEntry> search(String query) {
        return jdbc.sql("""
                SELECT * FROM dictionary_entry WHERE strpos(lower(word), lower(?)) > 0
                ORDER BY lower(word), id
                """).param(query).query(DictionaryEntry.class).list();
    }
}
