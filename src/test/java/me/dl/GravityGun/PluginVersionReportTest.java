package me.dl.GravityGun;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the installed plugin version against the real GitHub repository and
 * prints a human-readable report during the test run.
 *
 * <p>Pass {@code -Pgravitygun.latestVersion=0.5.1} to use an explicit version
 * instead of the GitHub request, for example when running offline.</p>
 */
class PluginVersionReportTest {
    private static final String GITHUB_REPO = "DL-03/GravityGun";
    private static final String LATEST_VERSION_PROPERTY = "gravitygun.latestVersion";

    @Test
    void printsInstalledVersionComparison() {
        String installedVersion = readInstalledVersion();
        String latestOverride = System.getProperty(LATEST_VERSION_PROPERTY, "").trim();

        String latestVersion;
        String latestSource;
        if (latestOverride.isEmpty()) {
            GitHubVersionClient.LatestVersion latest = fetchLatestVersionFromGitHub();
            latestVersion = latest.version();
            latestSource = latest.source() == GitHubVersionClient.Source.RELEASE
                    ? "GitHub release"
                    : "GitHub tag";
        } else {
            latestVersion = latestOverride;
            latestSource = "parameter override";
        }

        VersionResolver.VersionStatus status =
                VersionResolver.compareVersions(installedVersion, latestVersion);
        printReport("installed plugin", installedVersion, latestVersion, latestSource, status);

        assertTrue(installedVersion.matches("\\d+(\\.\\d+)*"),
                "The packaged plugin version should look like 1.2.3, got: " + installedVersion);
        assertTrue(latestVersion.matches("\\d+(\\.\\d+)*"),
                "The GitHub version should look like 1.2.3, got: " + latestVersion);
        assertNotEquals(VersionResolver.VersionStatus.UNKNOWN, status);
    }

    @Test
    void printsEveryComparisonOutcome() {
        VersionResolver.VersionStatus outdated =
                VersionResolver.compareVersions("1.2.3", "1.2.4");
        VersionResolver.VersionStatus upToDate =
                VersionResolver.compareVersions("1.2.3", "1.2.3");
        VersionResolver.VersionStatus newer =
                VersionResolver.compareVersions("1.2.4", "1.2.3");

        printReport("example", "1.2.3", "1.2.4", null, outdated);
        printReport("example", "1.2.3", "1.2.3", null, upToDate);
        printReport("example", "1.2.4", "1.2.3", null, newer);

        assertEquals(VersionResolver.VersionStatus.OUTDATED, outdated);
        assertEquals(VersionResolver.VersionStatus.UP_TO_DATE, upToDate);
        assertEquals(VersionResolver.VersionStatus.NEWER, newer);
    }

    private GitHubVersionClient.LatestVersion fetchLatestVersionFromGitHub() {
        try {
            return new GitHubVersionClient(GITHUB_REPO).fetchLatestVersion();
        } catch (Exception exception) {
            throw new AssertionError(
                    "Unable to fetch the latest GravityGun version from GitHub. "
                            + "Use -Pgravitygun.latestVersion=<version> to run offline.",
                    exception);
        }
    }

    private String readInstalledVersion() {
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            assertNotNull(stream, "Missing packaged paper-plugin.yml resource");

            Map<String, Object> metadata = new Yaml().load(stream);
            assertNotNull(metadata, "paper-plugin.yml is empty");

            Object version = metadata.get("version");
            assertNotNull(version, "paper-plugin.yml has no version");
            return String.valueOf(version);
        } catch (IOException exception) {
            throw new AssertionError("Unable to read paper-plugin.yml", exception);
        }
    }

    private void printReport(String label,
                             String installedVersion,
                             String latestVersion,
                             String latestSource,
                             VersionResolver.VersionStatus status) {
        System.out.println();
        System.out.println("=== GravityGun version check (" + label + ") ===");
        System.out.println("Installed version : " + installedVersion);
        System.out.println("Latest version    : " + latestVersion
                + (latestSource == null ? "" : " (" + latestSource + ")"));
        System.out.println("Result            : " + describe(status));
        System.out.println();
    }

    private String describe(VersionResolver.VersionStatus status) {
        return switch (status) {
            case OUTDATED -> "OUTDATED (установленная версия старая, доступно обновление)";
            case UP_TO_DATE -> "UP TO DATE (установленная версия актуальна)";
            case NEWER -> "NEWER (установленная версия новее последней версии на GitHub)";
            case UNKNOWN -> "UNKNOWN (невозможно сравнить версии)";
        };
    }
}
