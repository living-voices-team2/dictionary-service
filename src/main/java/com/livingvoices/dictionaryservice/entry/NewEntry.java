package com.livingvoices.dictionaryservice.entry;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record NewEntry(@NotBlank @Size(max = 255) String word,
                       @NotBlank @Size(max = 4000) String translation,
                       @NotNull @Positive Long recordingId,
                       @NotNull @Positive Long transcriptionId) {}
