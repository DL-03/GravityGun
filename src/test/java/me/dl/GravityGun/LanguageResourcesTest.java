package me.dl.GravityGun;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageResourcesTest {
    private static final List<String> BUNDLED_LANGUAGES =
            List.of("en_us", "en_gb", "ru_ru", "uk_ua");

    @Test
    void everyBundledLanguagePackIsCurrent() {
        for (String language : BUNDLED_LANGUAGES) {
            Map<String, Object> messages = loadBundledLanguage(language);
            Object versionValue = messages.get("version");

            assertInstanceOf(Number.class, versionValue, language + " has no numeric version");
            int version = ((Number) versionValue).intValue();
            assertTrue(version >= LanguageResolver.REQUIRED_LANGUAGE_VERSION,
                    language + " language pack version " + version
                            + " is older than required " + LanguageResolver.REQUIRED_LANGUAGE_VERSION);
        }
    }

    @Test
    void everyBundledLanguagePackHasTheSameKeys() {
        Set<String> expectedKeys = loadBundledLanguage(LanguageResolver.DEFAULT_LANGUAGE).keySet();

        for (String language : BUNDLED_LANGUAGES) {
            assertEquals(expectedKeys, loadBundledLanguage(language).keySet(),
                    language + " does not translate the same message keys as "
                            + LanguageResolver.DEFAULT_LANGUAGE);
        }
    }

    @Test
    void everyBundledMessageHasText() {
        for (String language : BUNDLED_LANGUAGES) {
            Map<String, Object> messages = loadBundledLanguage(language);

            for (Map.Entry<String, Object> entry : messages.entrySet()) {
                if ("version".equals(entry.getKey())) continue;

                assertInstanceOf(String.class, entry.getValue(),
                        language + "." + entry.getKey() + " is not a string");
                assertFalse(((String) entry.getValue()).isBlank(),
                        language + "." + entry.getKey() + " is blank");
            }
        }
    }

    @Test
    void bundledDefaultsOnlyFillMissingKeysInAnOutdatedUserFile() {
        Map<String, Object> bundled = loadBundledLanguage(LanguageResolver.DEFAULT_LANGUAGE);

        Map<String, Object> userFile = new LinkedHashMap<>();
        userFile.put("version", 1);
        userFile.put("message.no-permission", "<red>Custom translation");

        Map<String, Object> missing = LanguageResolver.missingMessages(bundled, userFile.keySet());

        assertFalse(missing.containsKey("message.no-permission"),
                "an existing user translation must not be overwritten");
        assertFalse(missing.containsKey("version"),
                "the version key is handled separately from message defaults");
        assertTrue(missing.containsKey("message.gg.help"),
                "new bundled messages should be added to an outdated user file");
        assertTrue(LanguageResolver.isOutdated(
                        ((Number) userFile.get("version")).intValue(),
                        LanguageResolver.REQUIRED_LANGUAGE_VERSION),
                "the simulated user file should be recognized as outdated");
    }

    private Map<String, Object> loadBundledLanguage(String language) {
        String resource = "/langs/" + language + ".yml";

        try (InputStream stream = getClass().getResourceAsStream(resource)) {
            assertNotNull(stream, "Missing bundled language resource " + resource);

            Map<String, Object> loaded = new Yaml().load(stream);
            assertNotNull(loaded, "Bundled language resource " + resource + " is empty");
            return loaded;
        } catch (IOException exception) {
            throw new AssertionError("Unable to read " + resource, exception);
        }
    }
}
