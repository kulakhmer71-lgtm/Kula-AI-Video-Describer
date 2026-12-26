package com.kula.dubbing;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class LanguageCatalogTest {
    @Test
    public void preservesAllEightyOneReferenceLanguageChoices() {
        assertEquals(81, LanguageCatalog.all().size());
        Set<String> locales = new HashSet<>();
        for (LanguageCatalog.LanguageOption language : LanguageCatalog.all()) {
            assertNotNull(language.name);
            assertFalse(language.name.trim().isEmpty());
            assertNotNull(language.flag);
            assertNotNull(language.localeTag);
            assertFalse(language.localeTag.trim().isEmpty());
            assertNotNull(language.translationCode);
            assertFalse(language.translationCode.trim().isEmpty());
            assertTrue("Duplicate locale: " + language.localeTag,
                    locales.add(language.localeTag));
            assertTrue(language.displayName().contains(language.name));
            assertTrue(language.displayName().contains(language.localeTag));
        }
    }

    @Test
    public void keepsRegionalLanguageVariantsAsSeparatePickerEntries() {
        assertContainsLocale("zh-CN");
        assertContainsLocale("zh-TW");
        assertContainsLocale("en-AU");
        assertContainsLocale("en-GB");
        assertContainsLocale("en-US");
        assertContainsLocale("fr-CA");
        assertContainsLocale("fr-FR");
        assertContainsLocale("es-ES");
        assertContainsLocale("es-US");
    }

    @Test
    public void enablesOnlyTheInitialOfflineRecognitionLanguageSet() {
        Set<String> expected = new HashSet<>();
        expected.add("zh-CN");
        expected.add("zh-TW");
        expected.add("en-AU");
        expected.add("en-GB");
        expected.add("en-US");
        expected.add("ja-JP");
        expected.add("ko-KR");
        expected.add("th-TH");
        expected.add("lo-LA");
        expected.add("km-KH");

        Set<String> actual = new HashSet<>();
        for (LanguageCatalog.LanguageOption language : LanguageCatalog.all()) {
            if (language.recognizerCode != null) actual.add(language.localeTag);
        }
        assertEquals(expected, actual);
    }

    @Test
    public void mapsLanguageVariantsToWhisperLanguageCodes() {
        assertEquals("zh", find("zh-CN").recognizerCode);
        assertEquals("zh", find("zh-TW").recognizerCode);
        assertEquals("en", find("en-AU").recognizerCode);
        assertEquals("en", find("en-GB").recognizerCode);
        assertEquals("en", find("en-US").recognizerCode);
        assertEquals("ja", find("ja-JP").recognizerCode);
        assertEquals("ko", find("ko-KR").recognizerCode);
        assertEquals("th", find("th-TH").recognizerCode);
        assertEquals("lo", find("lo-LA").recognizerCode);
        assertEquals("km", find("km-KH").recognizerCode);
    }

    @Test
    public void leavesOtherLanguagesVisibleButMarksOfflineRecognitionUnavailable() {
        LanguageCatalog.LanguageOption french = find("fr-FR");
        LanguageCatalog.LanguageOption arabic = find("ar-SA");
        assertNotNull(french);
        assertNotNull(arabic);
        assertNull(french.recognizerCode);
        assertNull(arabic.recognizerCode);
        assertNotNull(french.translationCode);
        assertNotNull(arabic.translationCode);
    }

    private static void assertContainsLocale(String localeTag) {
        assertNotNull("Missing locale " + localeTag, find(localeTag));
    }

    private static LanguageCatalog.LanguageOption find(String localeTag) {
        for (LanguageCatalog.LanguageOption language : LanguageCatalog.all()) {
            if (localeTag.equals(language.localeTag)) return language;
        }
        return null;
    }
}
