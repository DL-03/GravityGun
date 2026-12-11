package me.dl.GravityGun;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageResolverTest {

    @Test
    void normalizesLocaleCodes() {
        assertEquals("en_us", LanguageResolver.normalize("en_us"));
        assertEquals("en_us", LanguageResolver.normalize("EN-US"));
        assertEquals("ru_ru", LanguageResolver.normalize(" Ru_RU "));
        assertEquals("zh_cn", LanguageResolver.normalize("zh-CN"));
        assertNull(LanguageResolver.normalize(null));
        assertNull(LanguageResolver.normalize(""));
        assertNull(LanguageResolver.normalize("   "));
    }

    @Test
    void usesConfiguredFallbackWhenLanguageIsBlank() {
        assertEquals("en_us", LanguageResolver.normalizeOrDefault(null, "en_us"));
        assertEquals("en_us", LanguageResolver.normalizeOrDefault("  ", "en_us"));
        assertEquals("uk_ua", LanguageResolver.normalizeOrDefault("UK-ua", "en_us"));
        assertEquals("en_us", LanguageResolver.normalizeOrDefault(null, null));
    }

    @Test
    void playerLocaleWinsWhenItIsLoaded() {
        Set<String> loaded = Set.of("en_us", "ru_ru", "uk_ua");

        assertEquals("ru_ru", LanguageResolver.resolveLanguage("ru_RU", "en_us", "en_us", loaded));
        assertEquals("uk_ua", LanguageResolver.resolveLanguage("uk-ua", "ru_ru", "en_us", loaded));
    }

    @Test
    void serverLanguageWinsWhenPlayerLocaleIsNotLoaded() {
        Set<String> loaded = Set.of("en_us", "ru_ru");

        assertEquals("ru_ru", LanguageResolver.resolveLanguage("fr_fr", "ru_ru", "en_us", loaded));
        assertEquals("ru_ru", LanguageResolver.resolveLanguage(null, "ru_ru", "en_us", loaded));
    }

    @Test
    void defaultLanguageIsUsedWhenNeitherRequestedNorServerIsLoaded() {
        Set<String> loaded = Set.of("en_us");

        assertEquals("en_us", LanguageResolver.resolveLanguage("fr_fr", "de_de", "en_us", loaded));
        assertEquals("en_us", LanguageResolver.resolveLanguage(null, null, "en_us", loaded));
        assertEquals("en_us", LanguageResolver.resolveLanguage("fr_fr", "de_de", null, loaded));
    }

    @Test
    void defaultLanguageIsReturnedWhenNothingIsLoaded() {
        assertEquals("en_us", LanguageResolver.resolveLanguage("fr_fr", "ru_ru", "en_us", Set.of()));
        assertEquals("en_us", LanguageResolver.resolveLanguage("fr_fr", "ru_ru", "en_us", null));
    }

    @Test
    void normalizedRequestedLanguageMatchesLoadedLanguage() {
        assertEquals("en_gb", LanguageResolver.resolveLanguage(
                "EN-GB", "ru_ru", "en_us", Set.of("en_gb", "ru_ru")));
    }

    @Test
    void missingMessagesReturnsOnlyAbsentBundledKeys() {
        Map<String, Object> bundled = new LinkedHashMap<>();
        bundled.put("a", "bundled-a");
        bundled.put("b", "bundled-b");
        bundled.put("c", "bundled-c");

        Map<String, Object> missing = LanguageResolver.missingMessages(
                bundled, Set.of("a", "c", "custom"));

        assertEquals(Map.of("b", "bundled-b"), missing);
        assertFalse(missing.containsKey("a"));
        assertFalse(missing.containsKey("c"));
    }

    @Test
    void missingMessagesHandlesMissingBundledOrExistingData() {
        assertTrue(LanguageResolver.missingMessages(null, Set.of()).isEmpty());
        assertTrue(LanguageResolver.missingMessages(Map.of(), Set.of("a")).isEmpty());
        assertEquals(Map.of("a", "A"), LanguageResolver.missingMessages(Map.of("a", "A"), null));
    }

    @Test
    void detectsOutdatedLanguageFiles() {
        assertTrue(LanguageResolver.isOutdated(7, 8));
        assertFalse(LanguageResolver.isOutdated(8, 8));
        assertFalse(LanguageResolver.isOutdated(9, 8));
        assertTrue(LanguageResolver.isOutdated(0, LanguageResolver.REQUIRED_LANGUAGE_VERSION));
        assertFalse(LanguageResolver.isOutdated(
                LanguageResolver.REQUIRED_LANGUAGE_VERSION,
                LanguageResolver.REQUIRED_LANGUAGE_VERSION));
    }
}
