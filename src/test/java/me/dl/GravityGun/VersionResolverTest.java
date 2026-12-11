package me.dl.GravityGun;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionResolverTest {

    @ParameterizedTest
    @CsvSource({
            "0.5.0, 0.5.1, true",
            "0.5.0, 0.6.0, true",
            "0.5.0, 1.0.0, true",
            "0.5.1, 0.5.0, false",
            "0.6.0, 0.5.0, false",
            "1.0.0, 0.9.9, false",
            "0.5.0, 0.5.0, false",
            "0.5, 0.5.0, false",
            "0.5.0, 0.5, false",
            "0.5, 0.5.1, true",
            "0.5.0, 0.5.0.1, true",
            "1.0.0.0, 1.0.0.1, true",
            "0.5.0, 0.5.0_BETA, false",
            "0.5.0_BETA, 0.5.0, false",
            "0.5.0, v0.5.1, true",
            "1.2.3, 1.2.3-SNAPSHOT, false",
            "abc, 1.0, true",
            "1.0, abc, false"
    })
    void comparesDotSeparatedVersions(String localVersion, String remoteVersion, boolean expected) {
        assertEquals(expected, VersionResolver.isNewerVersion(localVersion, remoteVersion));
    }

    @Test
    void neverReportsAnUpdateWhenEitherVersionIsMissing() {
        assertFalse(VersionResolver.isNewerVersion(null, "1.0.0"));
        assertFalse(VersionResolver.isNewerVersion("1.0.0", null));
        assertFalse(VersionResolver.isNewerVersion(null, null));
    }

    @ParameterizedTest
    @CsvSource({
            "0.5.0, 0.5.1, OUTDATED",
            "0.5.0, 0.6.0, OUTDATED",
            "0.5.0, 1.0.0, OUTDATED",
            "0.5.0, 0.5.0, UP_TO_DATE",
            "0.5, 0.5.0, UP_TO_DATE",
            "0.5.1, 0.5.0, NEWER",
            "1.0.0, 0.9.9, NEWER",
            "v0.5.0, 0.5.0, UP_TO_DATE"
    })
    void classifiesInstalledVersionAgainstLatest(String installedVersion,
                                                 String latestVersion,
                                                 VersionResolver.VersionStatus expected) {
        assertEquals(expected, VersionResolver.compareVersions(installedVersion, latestVersion));
    }

    @Test
    void returnsUnknownWhenOneOfTheVersionsIsMissing() {
        assertEquals(VersionResolver.VersionStatus.UNKNOWN,
                VersionResolver.compareVersions(null, "1.0.0"));
        assertEquals(VersionResolver.VersionStatus.UNKNOWN,
                VersionResolver.compareVersions("1.0.0", null));
        assertEquals(VersionResolver.VersionStatus.UNKNOWN,
                VersionResolver.compareVersions(null, null));
    }

    @Test
    void normalizesGitHubReleaseTags() {
        assertEquals("1.2.3", VersionResolver.normalizeTag("v1.2.3"));
        assertEquals("1.2.3", VersionResolver.normalizeTag("V1.2.3"));
        assertEquals("1.2.3", VersionResolver.normalizeTag("  v1.2.3  "));
        assertEquals("1.2.3", VersionResolver.normalizeTag("1.2.3_BETA"));
        assertEquals("1.2.3", VersionResolver.normalizeTag("1.2.3_alpha"));
        assertEquals("1.2.3", VersionResolver.normalizeTag("1.2.3_SNAPSHOT"));
        assertEquals("release-1", VersionResolver.normalizeTag("release-1"));
        assertEquals("", VersionResolver.normalizeTag(null));
    }

    @Test
    void extractsTagNameFromGitHubReleaseResponse() {
        String response = """
                {
                  "url": "https://api.github.com/repos/DL-03/GravityGun/releases/1",
                  "tag_name" : "v0.5.1",
                  "name": "GravityGun 0.5.1"
                }
                """;

        assertEquals("v0.5.1", VersionResolver.extractTagName(response));
    }

    @Test
    void returnsNullWhenGitHubResponseHasNoTagName() {
        assertNull(VersionResolver.extractTagName("{\"message\": \"Not Found\"}"));
        assertNull(VersionResolver.extractTagName(""));
        assertNull(VersionResolver.extractTagName(null));
    }

    @Test
    void extractsHighestVersionFromGitHubTagsResponse() {
        String response = """
                [
                  {"name": "0.4.1_BETA", "commit": {"sha": "abc"}},
                  {"name": "0.10.0", "commit": {"sha": "def"}},
                  {"name": "0.9.9", "commit": {"sha": "ghi"}},
                  {"name": "v0.2.0", "commit": {"sha": "jkl"}},
                  {"name": "nightly", "commit": {"sha": "mno"}}
                ]
                """;

        assertEquals("0.10.0", VersionResolver.extractHighestTagName(response));
    }

    @Test
    void returnsNullWhenGitHubTagsResponseHasNoTags() {
        assertNull(VersionResolver.extractHighestTagName("[]"));
        assertNull(VersionResolver.extractHighestTagName("{\"message\": \"Not Found\"}"));
        assertNull(VersionResolver.extractHighestTagName(""));
        assertNull(VersionResolver.extractHighestTagName(null));
    }

    @Test
    void parsesVersionSegmentsWithSuffixesAndInvalidInput() {
        assertEquals(3, VersionResolver.parseVersionPart("3"));
        assertEquals(3, VersionResolver.parseVersionPart("3_BETA"));
        assertEquals(3, VersionResolver.parseVersionPart("3-SNAPSHOT"));
        assertEquals(0, VersionResolver.parseVersionPart("beta"));
        assertEquals(0, VersionResolver.parseVersionPart(""));
        assertEquals(0, VersionResolver.parseVersionPart(null));
        assertEquals(0, VersionResolver.parseVersionPart("999999999999999999999"));
    }

    @Test
    void treatsTrailingZeroSegmentsAsEqual() {
        assertFalse(VersionResolver.isNewerVersion("1.2", "1.2.0"));
        assertFalse(VersionResolver.isNewerVersion("1.2.0", "1.2"));
        assertTrue(VersionResolver.isNewerVersion("1.2", "1.2.0.1"));
    }
}
