package com.kula.dubbing;

import org.junit.Test;
import static org.junit.Assert.*;

public class DubbingRequestCacheTest {
    @Test public void translationCacheSeparatesSourceLanguageAndText() {
        DubbingRequestCache cache = new DubbingRequestCache();
        assertNull(cache.getTranslation("hello", "en"));
        cache.putTranslation("hello", "en", "សួស្តី");
        assertEquals("សួស្តី", cache.getTranslation("hello", "en"));
        assertNull(cache.getTranslation("hello", "fr"));
        assertNull(cache.getTranslation("hello!", "en"));
    }

    @Test public void speechCacheUsesTextVoiceStyleAndRate() {
        DubbingRequestCache cache = new DubbingRequestCache();
        byte[] wav = new byte[]{1, 2, 3};
        cache.putSpeech("សួស្តី", "Kore", "calm", 1.0, wav);
        assertArrayEquals(wav, cache.getSpeech("សួស្តី", "Kore", "calm", 1.0));
        assertNull(cache.getSpeech("សួស្តី", "Puck", "calm", 1.0));
        assertNull(cache.getSpeech("សួស្តី", "Kore", "bright", 1.0));
        assertNull(cache.getSpeech("សួស្តី", "Kore", "calm", 1.1));
    }

    @Test public void cachedAudioIsCopiedAndBounded() {
        DubbingRequestCache cache = new DubbingRequestCache();
        byte[] wav = new byte[]{4, 5, 6};
        cache.putSpeech("text", "Kore", "style", 1.0, wav);
        wav[0] = 99;
        byte[] returned = cache.getSpeech("text", "Kore", "style", 1.0);
        assertArrayEquals(new byte[]{4, 5, 6}, returned);
        returned[1] = 99;
        assertArrayEquals(new byte[]{4, 5, 6},
                cache.getSpeech("text", "Kore", "style", 1.0));
        byte[] tooLarge = new byte[2 * 1024 * 1024 + 1];
        cache.putSpeech("large", "Kore", "style", 1.0, tooLarge);
        assertNull(cache.getSpeech("large", "Kore", "style", 1.0));
        assertEquals(3, cache.cachedAudioBytes());
    }

    @Test public void translationCacheEvictsOldestEntryAtLimit() {
        DubbingRequestCache cache = new DubbingRequestCache();
        for (int i = 0; i < 513; i++) {
            cache.putTranslation("source-" + i, "en", "target-" + i);
        }
        assertEquals(512, cache.cachedTranslationCount());
        assertNull(cache.getTranslation("source-0", "en"));
        assertEquals("target-512", cache.getTranslation("source-512", "en"));
    }
}
