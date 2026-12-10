package com.livingvoices.dictionaryservice.entry;

import java.util.HashMap;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/entries")
class EntryController {
    private final EntryRepository entries;
    private final RecordingAccess access;

    EntryController(EntryRepository entries, RecordingAccess access) {
        this.entries = entries;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DictionaryEntry create(@Valid @RequestBody NewEntry request, @AuthenticationPrincipal Jwt user) {
        if (user.getSubject() == null || user.getSubject().isBlank()
                || !access.permits(request.recordingId(), user.getTokenValue())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return entries.insert(request, user.getSubject());
    }

    @GetMapping
    List<DictionaryEntry> browse(@RequestParam(defaultValue = "") String query, @AuthenticationPrincipal Jwt user) {
        // Recheck each distinct source for each request so a consent change affects the next read.
        var permitted = new HashMap<Long, Boolean>();
        return entries.search(query.strip()).stream()
                .filter(entry -> permitted.computeIfAbsent(entry.recordingId(),
                        id -> access.permits(id, user.getTokenValue())))
                .toList();
    }

    @GetMapping("/{id}")
    DictionaryEntry get(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
        return entries.find(id).filter(entry -> access.permits(entry.recordingId(), user.getTokenValue()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
