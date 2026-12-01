package com.aieng.medhelp.platform.kb.store;

/** Chunk metadata keys (PLAT-S17). Document-level values are repeated on every chunk. */
public final class ChunkMetadata {

    public static final String DOC_ID = "docId";
    public static final String TITLE = "title";
    public static final String DISEASES = "diseases";
    public static final String TYPE = "type";
    public static final String YEAR = "year";
    public static final String SOURCE = "source";
    public static final String SECTION = "section";
    public static final String PAGE = "page";
    public static final String CHUNK_INDEX = "chunkIndex";
    public static final String UPLOADED_BY = "uploadedBy";
    public static final String UPLOADED_AT = "uploadedAt";
    public static final String CONTENT_HASH = "contentHash";

    private ChunkMetadata() {
    }

    public static String chunkId(String docId, int index) {
        return docId + "#" + index;
    }
}
