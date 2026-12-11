package me.dl.GravityGun;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure helpers for reading release tags and comparing plugin versions.
 *
 * <p>This class intentionally has no Bukkit/Paper dependencies so the update
 * checker logic can be unit tested without a running server.</p>
 */
public final class VersionResolver {
    public enum VersionStatus {
        /** The installed version is older than the latest published version. */
        OUTDATED,
        /** The installed version matches the latest published version. */
        UP_TO_DATE,
        /** The installed version is newer than the latest published version. */
        NEWER,
        /** One of the versions is missing, so no comparison is possible. */
        UNKNOWN
    }

    private static final Pattern TAG_NAME_PATTERN =
            Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TAG_LIST_NAME_PATTERN =
            Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PRERELEASE_SUFFIX_PATTERN =
            Pattern.compile("(?i)_(?:BETA|ALPHA|SNAPSHOT)");

    private VersionResolver() {
    }

    /**
     * Extracts the {@code tag_name} value from a GitHub release response.
     *
     * @return the raw tag, or {@code null} when the response has no tag
     */
    public static String extractTagName(String responseBody) {
        if (responseBody == null) return null;
        Matcher matcher = TAG_NAME_PATTERN.matcher(responseBody);
        return matcher.find() ? matcher.group(1) : null;
    }

    /**
     * Extracts the highest version from a GitHub tags response.
     *
     * <p>Repositories that use tags without publishing GitHub releases still
     * expose their versions through {@code /tags}; this is used as a fallback
     * when {@code /releases/latest} is unavailable.</p>
     *
     * @return the normalized highest tag, or {@code null} when no tags exist
     */
    public static String extractHighestTagName(String responseBody) {
        if (responseBody == null) return null;

        Matcher matcher = TAG_LIST_NAME_PATTERN.matcher(responseBody);
        String highest = null;
        while (matcher.find()) {
            String candidate = normalizeTag(matcher.group(1));
            if (candidate.isEmpty() || !Character.isDigit(candidate.charAt(0))) continue;

            if (highest == null
                    || compareVersions(candidate, highest) == VersionStatus.NEWER) {
                highest = candidate;
            }
        }
        return highest;
    }

    /**
     * Normalizes a release tag such as {@code v1.2.3_BETA} to {@code 1.2.3}.
     * Only a leading {@code v}/{@code V} is removed, so version names that
     * merely contain the letter are not mangled.
     */
    public static String normalizeTag(String rawTag) {
        if (rawTag == null) return "";

        String value = rawTag.trim();
        if (!value.isEmpty() && (value.charAt(0) == 'v' || value.charAt(0) == 'V')) {
            value = value.substring(1);
        }
        value = PRERELEASE_SUFFIX_PATTERN.matcher(value).replaceAll("");
        return value.trim();
    }

    /**
     * Compares the installed version with the latest release and returns a
     * human-readable comparison status.
     */
    public static VersionStatus compareVersions(String installedVersion, String latestVersion) {
        if (installedVersion == null || latestVersion == null) return VersionStatus.UNKNOWN;

        String installed = normalizeTag(installedVersion);
        String latest = normalizeTag(latestVersion);

        String[] installedParts = installed.split("\\.");
        String[] latestParts = latest.split("\\.");
        int length = Math.max(installedParts.length, latestParts.length);

        for (int i = 0; i < length; i++) {
            int installedVal = i < installedParts.length ? parseVersionPart(installedParts[i]) : 0;
            int latestVal = i < latestParts.length ? parseVersionPart(latestParts[i]) : 0;

            if (latestVal > installedVal) return VersionStatus.OUTDATED;
            if (installedVal > latestVal) return VersionStatus.NEWER;
        }

        return VersionStatus.UP_TO_DATE;
    }

    /**
     * Compares two dot-separated versions and returns {@code true} when the
     * remote version is newer than the local one.
     */
    public static boolean isNewerVersion(String localVersion, String remoteVersion) {
        return compareVersions(localVersion, remoteVersion) == VersionStatus.OUTDATED;
    }

    /**
     * Parses one numeric version segment, ignoring suffixes such as
     * {@code _BETA} or {@code -SNAPSHOT}. Invalid input becomes {@code 0}.
     */
    static int parseVersionPart(String part) {
        if (part == null) return 0;

        String numeric = part.split("_")[0].replaceAll("[^0-9]", "");
        if (numeric.isEmpty()) return 0;

        try {
            return Integer.parseInt(numeric);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
