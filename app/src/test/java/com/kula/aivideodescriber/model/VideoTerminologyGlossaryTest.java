package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoTerminologyGlossaryTest {
    private VideoTimeline timeline() {
        VideoEvent event = new VideoEvent("dialogue", 100, 500,
                VideoEvent.Kind.DIALOGUE, "A speaker says a name.", null,
                Collections.singletonList("audio_1"), 0.9, "speaker_1", null, 3);
        return VideoTimeline.create(1000, Collections.singletonList(event));
    }

    private VideoTerminologyGlossary.Entry entry(String id, String source, String khmer,
            String... aliases) {
        return new VideoTerminologyGlossary.Entry(id, source, khmer, "en",
                VideoTerminologyGlossary.Category.PERSON_NAME, Arrays.asList(aliases),
                Collections.singletonList("dialogue"), 0.95);
    }

    @Test
    public void findsSourceTermAndAliasesCaseInsensitively() {
        VideoTerminologyGlossary glossary = VideoTerminologyGlossary.create(timeline(),
                Collections.singletonList(entry("name_1", "Sokha", "សុខា", "Mr. Sokha", "SOKHA")));
        assertEquals("សុខា", glossary.find(" sokha ").getKhmerTerm());
        assertEquals("សុខា", glossary.find("MR. SOKHA").getKhmerTerm());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownEventReferences() {
        VideoTerminologyGlossary.Entry bad = new VideoTerminologyGlossary.Entry(
                "term", "quantum", "ឃ្វాంటុំ", "en",
                VideoTerminologyGlossary.Category.TECHNICAL_TERM,
                Collections.<String>emptyList(), Collections.singletonList("missing"), 0.8);
        VideoTerminologyGlossary.create(timeline(), Collections.singletonList(bad));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsAliasCollisionBetweenEntries() {
        VideoTerminologyGlossary.create(timeline(), Arrays.asList(
                entry("one", "Sokha", "សុខា", "S."),
                entry("two", "S.", "អេស", "Sokha")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoTerminologyGlossary.Entry("term", "CPU", "ស៊ីភីយូ", "en",
                VideoTerminologyGlossary.Category.TECHNICAL_TERM,
                Collections.<String>emptyList(), Collections.singletonList("dialogue"), 1.2);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void glossaryEntriesAreImmutable() {
        VideoTerminologyGlossary.create(timeline(),
                Collections.singletonList(entry("name_1", "Sokha", "សុខា")))
                .getEntries().clear();
    }

    @Test
    public void unknownTermReturnsNullInsteadOfGuessing() {
        VideoTerminologyGlossary glossary = VideoTerminologyGlossary.create(
                timeline(), Collections.<VideoTerminologyGlossary.Entry>emptyList());
        assertNull(glossary.find("unmapped word"));
    }
}
