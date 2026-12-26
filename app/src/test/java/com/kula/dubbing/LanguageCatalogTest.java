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
    public void preservesTheExactReferencePickerOrder() {
        String[] expected = new String[]{
                "zh-CN", "zh-TW", "en-AU", "en-GB", "en-US", "fr-CA",
                "fr-FR", "de-DE", "hi-IN", "it-IT", "ja-JP", "ko-KR",
                "pt-BR", "es-ES", "es-US", "af-ZA", "ak-GH", "sq-AL",
                "am-ET", "ar-SA", "hy-AM", "az-AZ", "eu-ES", "be-BY",
                "bn-BD", "bg-BG", "my-MM", "ca-ES", "hr-HR", "cs-CZ",
                "da-DK", "nl-NL", "et-EE", "fil-PH", "fi-FI", "gl-ES",
                "ka-GE", "el-GR", "gu-IN", "ha-NG", "he-IL", "hu-HU",
                "is-IS", "id-ID", "jv-ID", "kn-IN", "kk-KZ", "km-KH",
                "rw-RW", "lo-LA", "lv-LV", "lt-LT", "mk-MK", "ms-MY",
                "ml-IN", "mr-IN", "mn-MN", "ne-NP", "nb-NO", "fa-IR",
                "pl-PL", "pa-IN", "ro-RO", "ru-RU", "sr-RS", "sd-PK",
                "si-LK", "sk-SK", "sl-SI", "su-ID", "sw-KE", "sv-SE",
                "ta-IN", "te-IN", "th-TH", "tr-TR", "uk-UA", "ur-PK",
                "uz-UZ", "vi-VN", "zu-ZA"
        };
        assertEquals(expected.length, LanguageCatalog.all().size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals("Locale at picker position " + i, expected[i],
                    LanguageCatalog.all().get(i).localeTag);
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
