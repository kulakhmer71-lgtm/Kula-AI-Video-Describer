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
    public void enablesEveryReferenceLocaleSupportedByPinnedWhisperRuntime() {
        Set<String> expected = new HashSet<>();
        expected.add("zh-CN");
        expected.add("zh-TW");
        expected.add("en-AU");
        expected.add("en-GB");
        expected.add("en-US");
        expected.add("fr-CA");
        expected.add("fr-FR");
        expected.add("de-DE");
        expected.add("hi-IN");
        expected.add("it-IT");
        expected.add("ja-JP");
        expected.add("ko-KR");
        expected.add("pt-BR");
        expected.add("es-ES");
        expected.add("es-US");
        expected.add("af-ZA");
        expected.add("sq-AL");
        expected.add("am-ET");
        expected.add("ar-SA");
        expected.add("hy-AM");
        expected.add("az-AZ");
        expected.add("eu-ES");
        expected.add("be-BY");
        expected.add("bn-BD");
        expected.add("bg-BG");
        expected.add("my-MM");
        expected.add("ca-ES");
        expected.add("hr-HR");
        expected.add("cs-CZ");
        expected.add("da-DK");
        expected.add("nl-NL");
        expected.add("et-EE");
        expected.add("fil-PH");
        expected.add("fi-FI");
        expected.add("gl-ES");
        expected.add("ka-GE");
        expected.add("el-GR");
        expected.add("gu-IN");
        expected.add("ha-NG");
        expected.add("he-IL");
        expected.add("hu-HU");
        expected.add("is-IS");
        expected.add("id-ID");
        expected.add("jv-ID");
        expected.add("kn-IN");
        expected.add("kk-KZ");
        expected.add("km-KH");
        expected.add("lo-LA");
        expected.add("lv-LV");
        expected.add("lt-LT");
        expected.add("mk-MK");
        expected.add("ms-MY");
        expected.add("ml-IN");
        expected.add("mr-IN");
        expected.add("mn-MN");
        expected.add("ne-NP");
        expected.add("nb-NO");
        expected.add("fa-IR");
        expected.add("pl-PL");
        expected.add("pa-IN");
        expected.add("ro-RO");
        expected.add("ru-RU");
        expected.add("sr-RS");
        expected.add("sd-PK");
        expected.add("si-LK");
        expected.add("sk-SK");
        expected.add("sl-SI");
        expected.add("su-ID");
        expected.add("sw-KE");
        expected.add("sv-SE");
        expected.add("ta-IN");
        expected.add("te-IN");
        expected.add("th-TH");
        expected.add("tr-TR");
        expected.add("uk-UA");
        expected.add("ur-PK");
        expected.add("uz-UZ");
        expected.add("vi-VN");

        Set<String> actual = new HashSet<>();
        for (LanguageCatalog.LanguageOption language : LanguageCatalog.all()) {
            if (language.recognizerCode != null) actual.add(language.localeTag);
        }
        assertEquals(expected, actual);
        assertEquals("Whisper v1.9.6 supports 78 of the 81 reference locales",
                78, actual.size());
    }

    @Test
    public void mapsReferenceLocalesToWhisperLanguageIds() {
        assertEquals("zh", find("zh-CN").recognizerCode);
        assertEquals("zh", find("zh-TW").recognizerCode);
        assertEquals("en", find("en-AU").recognizerCode);
        assertEquals("en", find("en-GB").recognizerCode);
        assertEquals("en", find("en-US").recognizerCode);
        assertEquals("fr", find("fr-CA").recognizerCode);
        assertEquals("fr", find("fr-FR").recognizerCode);
        assertEquals("de", find("de-DE").recognizerCode);
        assertEquals("hi", find("hi-IN").recognizerCode);
        assertEquals("it", find("it-IT").recognizerCode);
        assertEquals("ja", find("ja-JP").recognizerCode);
        assertEquals("ko", find("ko-KR").recognizerCode);
        assertEquals("pt", find("pt-BR").recognizerCode);
        assertEquals("es", find("es-ES").recognizerCode);
        assertEquals("es", find("es-US").recognizerCode);
        assertEquals("af", find("af-ZA").recognizerCode);
        assertEquals("sq", find("sq-AL").recognizerCode);
        assertEquals("am", find("am-ET").recognizerCode);
        assertEquals("ar", find("ar-SA").recognizerCode);
        assertEquals("hy", find("hy-AM").recognizerCode);
        assertEquals("az", find("az-AZ").recognizerCode);
        assertEquals("eu", find("eu-ES").recognizerCode);
        assertEquals("be", find("be-BY").recognizerCode);
        assertEquals("bn", find("bn-BD").recognizerCode);
        assertEquals("bg", find("bg-BG").recognizerCode);
        assertEquals("my", find("my-MM").recognizerCode);
        assertEquals("ca", find("ca-ES").recognizerCode);
        assertEquals("hr", find("hr-HR").recognizerCode);
        assertEquals("cs", find("cs-CZ").recognizerCode);
        assertEquals("da", find("da-DK").recognizerCode);
        assertEquals("nl", find("nl-NL").recognizerCode);
        assertEquals("et", find("et-EE").recognizerCode);
        assertEquals("tl", find("fil-PH").recognizerCode);
        assertEquals("fi", find("fi-FI").recognizerCode);
        assertEquals("gl", find("gl-ES").recognizerCode);
        assertEquals("ka", find("ka-GE").recognizerCode);
        assertEquals("el", find("el-GR").recognizerCode);
        assertEquals("gu", find("gu-IN").recognizerCode);
        assertEquals("ha", find("ha-NG").recognizerCode);
        assertEquals("he", find("he-IL").recognizerCode);
        assertEquals("hu", find("hu-HU").recognizerCode);
        assertEquals("is", find("is-IS").recognizerCode);
        assertEquals("id", find("id-ID").recognizerCode);
        assertEquals("jw", find("jv-ID").recognizerCode);
        assertEquals("kn", find("kn-IN").recognizerCode);
        assertEquals("kk", find("kk-KZ").recognizerCode);
        assertEquals("km", find("km-KH").recognizerCode);
        assertEquals("lo", find("lo-LA").recognizerCode);
        assertEquals("lv", find("lv-LV").recognizerCode);
        assertEquals("lt", find("lt-LT").recognizerCode);
        assertEquals("mk", find("mk-MK").recognizerCode);
        assertEquals("ms", find("ms-MY").recognizerCode);
        assertEquals("ml", find("ml-IN").recognizerCode);
        assertEquals("mr", find("mr-IN").recognizerCode);
        assertEquals("mn", find("mn-MN").recognizerCode);
        assertEquals("ne", find("ne-NP").recognizerCode);
        assertEquals("no", find("nb-NO").recognizerCode);
        assertEquals("fa", find("fa-IR").recognizerCode);
        assertEquals("pl", find("pl-PL").recognizerCode);
        assertEquals("pa", find("pa-IN").recognizerCode);
        assertEquals("ro", find("ro-RO").recognizerCode);
        assertEquals("ru", find("ru-RU").recognizerCode);
        assertEquals("sr", find("sr-RS").recognizerCode);
        assertEquals("sd", find("sd-PK").recognizerCode);
        assertEquals("si", find("si-LK").recognizerCode);
        assertEquals("sk", find("sk-SK").recognizerCode);
        assertEquals("sl", find("sl-SI").recognizerCode);
        assertEquals("su", find("su-ID").recognizerCode);
        assertEquals("sw", find("sw-KE").recognizerCode);
        assertEquals("sv", find("sv-SE").recognizerCode);
        assertEquals("ta", find("ta-IN").recognizerCode);
        assertEquals("te", find("te-IN").recognizerCode);
        assertEquals("th", find("th-TH").recognizerCode);
        assertEquals("tr", find("tr-TR").recognizerCode);
        assertEquals("uk", find("uk-UA").recognizerCode);
        assertEquals("ur", find("ur-PK").recognizerCode);
        assertEquals("uz", find("uz-UZ").recognizerCode);
        assertEquals("vi", find("vi-VN").recognizerCode);
    }

    @Test
    public void leavesWhisperUnsupportedLanguagesVisibleButUnavailableOffline() {
        LanguageCatalog.LanguageOption akan = find("ak-GH");
        LanguageCatalog.LanguageOption kinyarwanda = find("rw-RW");
        LanguageCatalog.LanguageOption zulu = find("zu-ZA");
        assertNotNull(akan);
        assertNotNull(kinyarwanda);
        assertNotNull(zulu);
        assertNull(akan.recognizerCode);
        assertNull(kinyarwanda.recognizerCode);
        assertNull(zulu.recognizerCode);
        assertNotNull(akan.translationCode);
        assertNotNull(kinyarwanda.translationCode);
        assertNotNull(zulu.translationCode);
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
