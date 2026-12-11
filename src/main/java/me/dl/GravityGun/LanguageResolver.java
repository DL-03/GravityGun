package me.dl.GravityGun;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure language-selection helpers used by {@link LanguageManager}.
 *
 * <p>Keeping this logic free of Bukkit types makes the fallback order and the
 * language-file merge rules unit testable without starting a server.</p>
 */
public final class LanguageResolver {
    public static final String DEFAULT_LANGUAGE = "en_us";
    public static final int REQUIRED_LANGUAGE_VERSION = 8;

    private LanguageResolver() {
    }

    /**
     * Normalizes Minecraft/Java locale codes to the format used by the
     * {@code langs} directory ({@code en_us}, {@code ru_ru}, ...).
     *
     * @return the normalized code, or {@code null} for blank input
     */
    public static String normalize(String language) {
        if (language == null) return null;

        String normalized = language.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * Normalizes a language code and uses {@code fallback} when it is blank.
     */
    public static String normalizeOrDefault(String language, String fallback) {
        String normalized = normalize(language);
        if (normalized != null) return normalized;

        String normalizedFallback = normalize(fallback);
        return normalizedFallback != null ? normalizedFallback : DEFAULT_LANGUAGE;
    }

    /**
     * Chooses which loaded language should be used for a message.
     *
     * <p>Priority: the requested language (usually the player's client locale),
     * then the server language, then the default language. Only languages
     * present in {@code loadedLanguages} are eligible, so an unavailable
     * translation never hides messages from a language that is available.</p>
     */
    public static String resolveLanguage(String requested,
                                         String serverLanguage,
                                         String fallbackLanguage,
                                         Set<String> loadedLanguages) {
        String requestedKey = normalize(requested);
        String serverKey = normalize(serverLanguage);
        String fallbackKey = normalizeOrDefault(fallbackLanguage, DEFAULT_LANGUAGE);

        if (isLoaded(requestedKey, loadedLanguages)) return requestedKey;
        if (isLoaded(serverKey, loadedLanguages)) return serverKey;
        if (isLoaded(fallbackKey, loadedLanguages)) return fallbackKey;

        // Nothing matched: resolve keys through the default/plugin fallback.
        return fallbackKey;
    }

    private static boolean isLoaded(String language, Set<String> loadedLanguages) {
        return language != null && loadedLanguages != null && loadedLanguages.contains(language);
    }

    /**
     * Returns the bundled entries that are missing from a user's language
     * file. Existing translations are never overwritten.
     */
    public static Map<String, Object> missingMessages(Map<String, Object> bundled,
                                                      Set<String> existingKeys) {
        Map<String, Object> missing = new LinkedHashMap<>();
        if (bundled == null) return missing;

        for (Map.Entry<String, Object> entry : bundled.entrySet()) {
            if (existingKeys == null || !existingKeys.contains(entry.getKey())) {
                missing.put(entry.getKey(), entry.getValue());
            }
        }
        return missing;
    }

    /**
     * A language file is outdated when its {@code version} is below the
     * version required by this plugin build.
     */
    public static boolean isOutdated(int fileVersion, int requiredVersion) {
        return fileVersion < requiredVersion;
    }
}
