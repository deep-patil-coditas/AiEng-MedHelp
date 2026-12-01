package com.aieng.medhelp.platform.kb.ingest;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;

/** cl100k_base token counting (PLAT-S15, PLAT-S16). Special-token text is treated as ordinary text. */
public final class TokenCounter {

    private final Encoding encoding = Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

    public int[] encode(String text) {
        return encoding.encodeOrdinary(text).toArray();
    }

    public int count(String text) {
        return encoding.countTokensOrdinary(text);
    }

    /** Decodes tokens {@code [from, to)}. */
    public String decode(int[] tokens, int from, int to) {
        IntArrayList list = new IntArrayList(to - from);
        for (int i = from; i < to; i++) {
            list.add(tokens[i]);
        }
        return encoding.decode(list);
    }
}
