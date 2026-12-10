package com.livingvoices.dictionaryservice.entry;

public record DictionaryEntry(long id, String word, String translation, long recordingId,
                              long transcriptionId, String dictionaryUserId) {}
