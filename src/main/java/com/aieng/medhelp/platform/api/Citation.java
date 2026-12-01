package com.aieng.medhelp.platform.api;

/** A citation: document id, title and a snippet of at most 300 chars (FR-TOOL-01). */
public record Citation(String docId, String title, String snippet) {
}
