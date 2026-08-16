package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyzeAudioRequest {
    private String audioBase64;
    private String chunkId;
    private String clientTimestamp;
    /** True sample rate (Hz) of the PCM chunk captured by the browser. The AI
     * engine's spectral speech analysis is calibrated per sample rate, so a
     * missing value falls back to the engine default (16 kHz). */
    private Integer sampleRate;
}
