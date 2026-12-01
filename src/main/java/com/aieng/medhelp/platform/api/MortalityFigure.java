package com.aieng.medhelp.platform.api;

/** One mortality figure with its source wording and citation (FR-TOOL-11). */
public record MortalityFigure(String figure, String context, Citation citation) {
}
