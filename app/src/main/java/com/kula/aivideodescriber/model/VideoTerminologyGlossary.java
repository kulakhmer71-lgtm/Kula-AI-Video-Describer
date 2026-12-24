package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Job-local terminology map for consistent Khmer rendering.
 * Entries are supplied by an analyzer/translator and must cite timeline events.
 * This class does not translate terms or decide that two terms are equivalent.
 */
public final class VideoTerminologyGlossary {
    public enum Category {
        PERSON_NAME,
        SPEAKER_LABEL,
        PLACE_NAME,
        ORGANIZATION_NAME,
        OBJECT_NAME,
        TECHNICAL_TERM,
        GENERAL_TERM
    }

    public static final class Entry {
        private final String id;
        private final String sourceTerm;
        private final String khmerTerm;
        private final String sourceLanguage;
        private final Category category;
        private final List<String> aliases;
        private final List<String> eventIds;
        private final double confidence;

        public Entry(String id, String sourceTerm, String khmerTerm,
                     String sourceLanguage, Category category, List<String> aliases,
                     List<String> eventIds, double confidence) {
            this.id = requireText(id, "id");
            this.sourceTerm = requireText(sourceTerm, "sourceTerm");
            this.khmerTerm = requireText(khmerTerm, "khmerTerm");
            this.sourceLanguage = requireText(sourceLanguage, "sourceLanguage");
            if (category == null) {
                throw new IllegalArgumentException("category is required.");
            }
            this.category = category;
            this.aliases = immutableUniqueList(aliases, "aliases", false);
            this.eventIds = immutableUniqueList(eventIds, "eventIds", true);
            if (Double.isNaN(confidence) || Double.isInfinite(confidence)
                    || confidence < 0.0 || confidence > 1.0) {
                throw new IllegalArgumentException("confidence must be between 0.0 and 1.0.");
            }
            this.confidence = confidence;
        }

        public String getId() { return id; }
        public String getSourceTerm() { return sourceTerm; }
        public String getKhmerTerm() { return khmerTerm; }
        public String getSourceLanguage() { return sourceLanguage; }
        public Category getCategory() { return category; }
        public List<String> getAliases() { return aliases; }
        public List<String> getEventIds() { return eventIds; }
        public double getConfidence() { return confidence; }
    }

    private final List<Entry> entries;
    private final Map<String, Entry> entriesById;
    private final Map<String, Entry> entriesBySourceTerm;

    private VideoTerminologyGlossary(List<Entry> entries) {
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        Map<String, Entry> ids = new LinkedHashMap<>();
        Map<String, Entry> terms = new LinkedHashMap<>();
        for (Entry entry : entries) {
            ids.put(entry.getId(), entry);
            terms.put(normalize(entry.getSourceTerm()), entry);
            for (String alias : entry.getAliases()) {
                terms.put(normalize(alias), entry);
            }
        }
        this.entriesById = Collections.unmodifiableMap(ids);
        this.entriesBySourceTerm = Collections.unmodifiableMap(terms);
    }

    public static VideoTerminologyGlossary create(VideoTimeline timeline, List<Entry> entries) {
        if (timeline == null || entries == null) {
            throw new IllegalArgumentException("timeline and entries must not be null.");
        }
        Set<String> knownEvents = new HashSet<>();
        for (VideoEvent event : timeline.getEvents()) knownEvents.add(event.getId());
        Set<String> ids = new HashSet<>();
        Set<String> terms = new HashSet<>();
        List<Entry> copy = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry == null) {
                throw new IllegalArgumentException("entries must not contain null.");
            }
            if (!ids.add(entry.getId())) {
                throw new IllegalArgumentException("Duplicate glossary entry id: " + entry.getId());
            }
            if (!terms.add(normalize(entry.getSourceTerm()))) {
                throw new IllegalArgumentException("Duplicate source term: " + entry.getSourceTerm());
            }
            for (String alias : entry.getAliases()) {
                if (!terms.add(normalize(alias))) {
                    throw new IllegalArgumentException("Source term or alias is already mapped: " + alias);
                }
            }
            for (String eventId : entry.getEventIds()) {
                if (!knownEvents.contains(eventId)) {
                    throw new IllegalArgumentException("Glossary entry references unknown event: " + eventId);
                }
            }
            copy.add(entry);
        }
        return new VideoTerminologyGlossary(copy);
    }

    public List<Entry> getEntries() { return entries; }
    public Map<String, Entry> getEntriesById() { return entriesById; }

    /** Finds an exact source term or alias, ignoring surrounding and letter case. */
    public Entry find(String sourceTermOrAlias) {
        if (sourceTermOrAlias == null || sourceTermOrAlias.trim().isEmpty()) {
            return null;
        }
        return entriesBySourceTerm.get(normalize(sourceTermOrAlias));
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static List<String> immutableUniqueList(List<String> values,
                                                     String field, boolean required) {
        if (values == null || (required && values.isEmpty())) {
            throw new IllegalArgumentException(field
                    + (required ? " must not be empty." : " must not be null."));
        }
        Set<String> seen = new HashSet<>();
        List<String> copy = new ArrayList<>();
        for (String value : values) {
            String valid = requireText(value, field);
            if (!seen.add(normalize(valid))) {
                throw new IllegalArgumentException("Duplicate value in " + field + ": " + valid);
            }
            copy.add(valid);
        }
        return Collections.unmodifiableList(copy);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }
}
