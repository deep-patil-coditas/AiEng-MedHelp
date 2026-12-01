package com.aieng.medhelp.platform.kb.store;

/** Loads and saves the vector store file (PLAT-S07, PLAT-S08). An interface so tests can make saving fail. */
public interface VectorStorePersister {

    /** Loads the file if it exists; returns false when there is no file. Fails clearly on an unreadable file. */
    boolean load();

    /** Atomically replaces the file with the current store content. */
    void save();
}
