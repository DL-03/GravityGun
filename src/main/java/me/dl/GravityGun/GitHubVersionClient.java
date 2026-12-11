package me.dl.GravityGun;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Fetches the latest GravityGun version from GitHub.
 *
 * <p>Uses the latest published release first. If the repository has no GitHub
 * releases but does have version tags, the highest tag is used instead.</p>
 */
public final class GitHubVersionClient {
    public enum Source {
        RELEASE,
        TAG
    }

    public record LatestVersion(String version, Source source, int statusCode) {
    }

    public static final class VersionLookupException extends IOException {
        private final int statusCode;
        private final boolean tagMissing;

        public VersionLookupException(String message, int statusCode, boolean tagMissing) {
            super(message);
            this.statusCode = statusCode;
            this.tagMissing = tagMissing;
        }

        public int statusCode() {
            return statusCode;
        }

        public boolean tagMissing() {
            return tagMissing;
        }
    }

    private static final String DEFAULT_API_BASE_URL = "https://api.github.com/repos/";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final String githubRepo;
    private final String apiBaseUrl;
    private final HttpClient httpClient;

    public GitHubVersionClient(String githubRepo) {
        this(githubRepo, DEFAULT_API_BASE_URL, HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build());
    }

    GitHubVersionClient(String githubRepo, String apiBaseUrl, HttpClient httpClient) {
        this.githubRepo = githubRepo;
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl : apiBaseUrl + "/";
        this.httpClient = httpClient;
    }

    /**
     * Looks up the latest version, preferring the latest release and falling
     * back to the highest version tag.
     */
    public LatestVersion fetchLatestVersion() throws IOException, InterruptedException {
        HttpResponse<String> releaseResponse = get("/releases/latest");
        int releaseStatus = releaseResponse.statusCode();

        if (releaseStatus == 200) {
            String releaseTag = VersionResolver.extractTagName(releaseResponse.body());
            if (releaseTag != null) {
                return new LatestVersion(
                        VersionResolver.normalizeTag(releaseTag), Source.RELEASE, releaseStatus);
            }
        }

        HttpResponse<String> tagsResponse = get("/tags?per_page=100");
        int tagsStatus = tagsResponse.statusCode();

        if (tagsStatus == 200) {
            String tag = VersionResolver.extractHighestTagName(tagsResponse.body());
            if (tag != null) {
                return new LatestVersion(tag, Source.TAG, tagsStatus);
            }

            throw new VersionLookupException(
                    "GitHub returned no version tags.", tagsStatus, true);
        }

        if (releaseStatus == 200) {
            throw new VersionLookupException(
                    "GitHub release response had no tag and the tags request returned HTTP "
                            + tagsStatus,
                    releaseStatus,
                    true);
        }

        throw new VersionLookupException(
                "GitHub releases/latest returned HTTP " + releaseStatus
                        + " and tags returned HTTP " + tagsStatus,
                releaseStatus,
                false);
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + githubRepo + path))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GravityGun-UpdateChecker")
                .GET()
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
