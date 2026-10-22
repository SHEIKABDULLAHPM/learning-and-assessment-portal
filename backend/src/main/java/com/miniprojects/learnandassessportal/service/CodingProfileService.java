package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.model.CodingProfile;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.CodingProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CodingProfileService {

    private static final Logger logger = LoggerFactory.getLogger(CodingProfileService.class);

    private final CodingProfileRepository codingProfileRepository;

    @Value("${github.token:}")
    private String githubToken;

    @Value("${coding-profile.http-connect-timeout-ms:5000}")
    private long connectTimeoutMs;

    @Value("${coding-profile.http-read-timeout-ms:10000}")
    private long readTimeoutMs;

    /**
     * Client for the external coding-profile APIs (LeetCode GraphQL, GitHub REST).
     *
     * <p>Built with explicit connect/read timeouts. A plain {@code new RestTemplate()}
     * uses {@code SimpleClientHttpRequestFactory}, whose timeouts are infinite by
     * default — an unreachable or slow third-party host would then hold the
     * request thread forever and, under load, exhaust the Tomcat thread pool
     * (a full backend outage rather than a degraded page).
     *
     * <p>Built in {@link #initRestTemplate()} rather than in a field
     * initializer: field initializers run before {@code @Value} injection, so the
     * timeout properties would still be 0 (= infinite) at that point.
     */
    private RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @jakarta.annotation.PostConstruct
    void initRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) connectTimeoutMs);
        factory.setReadTimeout((int) readTimeoutMs);
        this.restTemplate = new RestTemplate(factory);
        logger.info("Coding-profile HTTP client configured: connect={}ms read={}ms",
                connectTimeoutMs, readTimeoutMs);
    }

    public CodingProfile getOrCreate(User user) {
        return codingProfileRepository.findByUser_UserId(user.getUserId())
                .orElseGet(() -> {
                    CodingProfile cp = CodingProfile.builder().user(user).build();
                    return codingProfileRepository.save(cp);
                });
    }

    @Transactional
    public CodingProfile updateUsernames(User user, String leetcodeUsername, String githubUsername, String linkedinUrl) {
        CodingProfile cp = getOrCreate(user);
        if (leetcodeUsername != null) cp.setLeetcodeUsername(leetcodeUsername);
        if (githubUsername != null) cp.setGithubUsername(githubUsername);
        if (linkedinUrl != null) cp.setLinkedinUrl(linkedinUrl);
        return codingProfileRepository.save(cp);
    }

    public CodingProfile refreshLeetCode(User user) {
        CodingProfile cp = getOrCreate(user);
        if (cp.getLeetcodeUsername() == null || cp.getLeetcodeUsername().isBlank()) {
            throw new IllegalStateException("LeetCode username not set");
        }

        try {
            String username = cp.getLeetcodeUsername();

            String query = "{\"query\":\"query userProfile($username: String!) { " +
                    "matchedUser(username: $username) { " +
                    "username profile { ranking } " +
                    "submitStats { acSubmissionNum { difficulty count submissions } totalSubmissionNum { difficulty count submissions } } " +
                    "submissionCalendar " +
                    "} " +
                    "userContestRanking(username: $username) { rating attendedContestsCount } " +
                    "userContestRankingHistory(username: $username) { attended trendDirection problemsSolved totalProblems rating finishTimeInSeconds } " +
                    "}\",\"variables\":{\"username\":\"" + username + "\"}}";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("User-Agent", "Mozilla/5.0");
            headers.set("Referer", "https://leetcode.com/" + username);

            HttpEntity<String> entity = new HttpEntity<>(query, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    "https://leetcode.com/graphql",
                    HttpMethod.POST,
                    entity,
                    String.class
            );

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                JsonNode root = objectMapper.readTree(response.getBody());
                JsonNode data = root.get("data");
                cp.setLeetcodeRawJson(response.getBody());

                if (data != null && data.has("matchedUser") && !data.get("matchedUser").isNull()) {
                    JsonNode matchedUser = data.get("matchedUser");

                    JsonNode profileNode = matchedUser.get("profile");
                    if (profileNode != null) {
                        if (profileNode.has("ranking")) cp.setLeetcodeGlobalRank(profileNode.get("ranking").asText());
                    }

                    JsonNode submitStats = matchedUser.get("submitStats");
                    if (submitStats != null) {
                        if (submitStats.has("acSubmissionNum")) {
                            int easy = 0, medium = 0, hard = 0;
                            for (JsonNode node : submitStats.get("acSubmissionNum")) {
                                String difficulty = node.get("difficulty").asText();
                                int count = node.get("count").asInt();
                                switch (difficulty.toLowerCase()) {
                                    case "easy" -> easy = count;
                                    case "medium" -> medium = count;
                                    case "hard" -> hard = count;
                                }
                            }
                            int totalSolved = easy + medium + hard;
                            cp.setLeetcodeProblemsSolved(totalSolved);
                            cp.setLeetcodeEasySolved(easy);
                            cp.setLeetcodeMediumSolved(medium);
                            cp.setLeetcodeHardSolved(hard);
                            // Accepted submissions: use the "All" entry's `submissions`
                            // (total accepted attempts) — the per-difficulty `count` is
                            // the solved-count, not accepted submissions.
                            cp.setLeetcodeAcceptedSubmissions(submissionCount(submitStats.get("acSubmissionNum")));
                        }
                        if (submitStats.has("totalSubmissionNum")) {
                            // Total submissions: same approach — the "All" entry's
                            // `submissions` field is the true attempt total.
                            cp.setLeetcodeTotalSubmissions(submissionCount(submitStats.get("totalSubmissionNum")));
                        }
                    }

                    if (matchedUser.has("submissionCalendar") && !matchedUser.get("submissionCalendar").isNull()) {
                        cp.setLeetcodeSubmissionCalendar(matchedUser.get("submissionCalendar").asText());
                    }
                }

                if (data != null && data.has("userContestRanking") && !data.get("userContestRanking").isNull()) {
                    JsonNode contest = data.get("userContestRanking");
                    if (contest.has("rating")) {
                        double rating = contest.get("rating").asDouble();
                        cp.setLeetcodeContestRating(String.format("%.0f", rating));
                    }
                }

                if (data != null && data.has("userContestRankingHistory") && !data.get("userContestRankingHistory").isNull()) {
                    JsonNode history = data.get("userContestRankingHistory");
                    List<Map<String, Object>> contestHistory = new ArrayList<>();
                    if (history.isArray()) {
                        for (JsonNode h : history) {
                            if (h.has("attended") && h.get("attended").asBoolean()) {
                                Map<String, Object> entry = new HashMap<>();
                                entry.put("rating", h.has("rating") ? h.get("rating").asDouble() : 0);
                                entry.put("problemsSolved", h.has("problemsSolved") ? h.get("problemsSolved").asInt() : 0);
                                entry.put("totalProblems", h.has("totalProblems") ? h.get("totalProblems").asInt() : 0);
                                entry.put("score", h.has("score") ? h.get("score").asDouble() : 0);
                                contestHistory.add(entry);
                            }
                        }
                    }
                    cp.setLeetcodeContestHistory(objectMapper.writeValueAsString(contestHistory));
                }

                cp.setLeetcodeLastFetched(LocalDateTime.now());
                cp.setLeetcodeRating(null);
                codingProfileRepository.save(cp);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to fetch LeetCode data: " + e.getMessage());
        }

        return cp;
    }

    public CodingProfile refreshGitHub(User user) {
        CodingProfile cp = getOrCreate(user);
        if (cp.getGithubUsername() == null || cp.getGithubUsername().isBlank()) {
            throw new IllegalStateException("GitHub username not set");
        }

        try {
            String username = cp.getGithubUsername();

            HttpHeaders headers = new HttpHeaders();
            headers.set("User-Agent", "Mozilla/5.0");
            headers.set("Accept", "application/vnd.github.v3+json");
            if (githubToken != null && !githubToken.isBlank()) {
                headers.set("Authorization", "Bearer " + githubToken);
            }

            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> userResp;
            try {
                userResp = restTemplate.exchange(
                        "https://api.github.com/users/" + username,
                        HttpMethod.GET,
                        entity,
                        String.class
                );
            } catch (org.springframework.web.client.HttpClientErrorException.Forbidden e) {
                handleRateLimit(cp, null, "user profile");
                return cp;
            }

            if (userResp.getStatusCode() == HttpStatus.OK && userResp.getBody() != null) {
                JsonNode userData = objectMapper.readTree(userResp.getBody());
                cp.setGithubRawJson(userResp.getBody());
                cp.setGithubPublicRepos(userData.has("public_repos") ? userData.get("public_repos").asInt() : 0);
                cp.setGithubFollowers(userData.has("followers") ? userData.get("followers").asInt() : 0);
                cp.setGithubFollowing(userData.has("following") ? userData.get("following").asInt() : 0);

                try {
                    ResponseEntity<String> reposResp = restTemplate.exchange(
                            "https://api.github.com/users/" + username + "/repos?sort=updated&per_page=30",
                            HttpMethod.GET,
                            entity,
                            String.class
                    );

                    if (reposResp.getStatusCode() == HttpStatus.OK && reposResp.getBody() != null) {
                        JsonNode repos = objectMapper.readTree(reposResp.getBody());
                        List<Map<String, Object>> pinned = new ArrayList<>();

                        if (repos.isArray()) {
                            int totalStars = 0, totalForks = 0;
                            List<JsonNode> repoList = new ArrayList<>();
                            repos.forEach(repoList::add);
                            repoList.sort((a, b) -> {
                                int aStars = a.has("stargazers_count") ? a.get("stargazers_count").asInt() : 0;
                                int bStars = b.has("stargazers_count") ? b.get("stargazers_count").asInt() : 0;
                                return Integer.compare(bStars, aStars);
                            });

                            for (JsonNode repo : repoList) {
                                totalStars += repo.has("stargazers_count") ? repo.get("stargazers_count").asInt() : 0;
                                totalForks += repo.has("forks_count") ? repo.get("forks_count").asInt() : 0;
                            }
                            cp.setGithubTotalStars(totalStars);
                            cp.setGithubTotalForks(totalForks);

                            for (int i = 0; i < Math.min(6, repoList.size()); i++) {
                                JsonNode repo = repoList.get(i);
                                Map<String, Object> pin = new HashMap<>();
                                pin.put("name", repo.has("name") ? repo.get("name").asText() : "");
                                pin.put("description", repo.has("description") && !repo.get("description").isNull() ? repo.get("description").asText() : "");
                                pin.put("stars", repo.has("stargazers_count") ? repo.get("stargazers_count").asInt() : 0);
                                pin.put("forks", repo.has("forks_count") ? repo.get("forks_count").asInt() : 0);
                                pin.put("language", repo.has("language") && !repo.get("language").isNull() ? repo.get("language").asText() : "");
                                pin.put("url", repo.has("html_url") ? repo.get("html_url").asText() : "");
                                pinned.add(pin);
                            }
                        }

                        cp.setGithubPinnedRepos(objectMapper.writeValueAsString(pinned));
                    } else if (reposResp.getStatusCode() == HttpStatus.FORBIDDEN) {
                        handleRateLimit(cp, reposResp, "repos");
                    }
                } catch (Exception ignored) {
                }

                // Total contributions: scrape the public profile's "contributions in
                // the last year" summary (works without a token, reflects GitHub's own
                // displayed total). Fall back to the events API if the scrape fails.
                int scrapedContributions = scrapeGithubContributions(username);
                if (scrapedContributions >= 0) {
                    cp.setGithubContributions(scrapedContributions);
                } else {
                    Calendar cal = Calendar.getInstance();
                    int currentYear = cal.get(Calendar.YEAR);
                    try {
                        ResponseEntity<String> eventsResp = restTemplate.exchange(
                                "https://api.github.com/users/" + username + "/events?per_page=100",
                                HttpMethod.GET,
                                entity,
                                String.class
                        );

                        if (eventsResp.getStatusCode() == HttpStatus.OK && eventsResp.getBody() != null) {
                            JsonNode events = objectMapper.readTree(eventsResp.getBody());
                            int contributions = 0;
                            if (events.isArray()) {
                                for (JsonNode event : events) {
                                    String createdAt = event.has("created_at") ? event.get("created_at").asText() : "";
                                    if (createdAt.startsWith(String.valueOf(currentYear))) {
                                        contributions++;
                                    }
                                }
                            }
                            cp.setGithubContributions(contributions);
                        } else if (eventsResp.getStatusCode() == HttpStatus.FORBIDDEN) {
                            handleRateLimit(cp, eventsResp, "events");
                        }
                    } catch (Exception ignored) {
                        cp.setGithubContributions(0);
                    }
                }

                // Fetch language stats
                try {
                    ResponseEntity<String> langResp = restTemplate.exchange(
                            "https://api.github.com/users/" + username + "/repos?per_page=100",
                            HttpMethod.GET,
                            entity,
                            String.class
                    );

                    if (langResp.getStatusCode() == HttpStatus.OK && langResp.getBody() != null) {
                        JsonNode repos = objectMapper.readTree(langResp.getBody());
                        Map<String, Integer> langCounts = new HashMap<>();
                        if (repos.isArray()) {
                            for (JsonNode repo : repos) {
                                String lang = repo.has("language") && !repo.get("language").isNull()
                                        ? repo.get("language").asText() : "Unknown";
                                langCounts.merge(lang, 1, (a, b) -> a + b);
                            }
                        }
                        List<Map<String, Object>> languages = new ArrayList<>();
                        langCounts.entrySet().stream()
                                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                                .forEach(e -> {
                                    Map<String, Object> entry = new HashMap<>();
                                    entry.put("name", e.getKey());
                                    entry.put("count", e.getValue());
                                    languages.add(entry);
                                });
                        cp.setGithubLanguages(objectMapper.writeValueAsString(languages));
                    } else if (langResp.getStatusCode() == HttpStatus.FORBIDDEN) {
                        handleRateLimit(cp, langResp, "languages");
                    }
                } catch (Exception ignored) {}

                // Fetch recent activity
                try {
                    ResponseEntity<String> eventsResp = restTemplate.exchange(
                            "https://api.github.com/users/" + username + "/events?per_page=10",
                            HttpMethod.GET,
                            entity,
                            String.class
                    );

                    if (eventsResp.getStatusCode() == HttpStatus.OK && eventsResp.getBody() != null) {
                        JsonNode events = objectMapper.readTree(eventsResp.getBody());
                        List<Map<String, Object>> activity = new ArrayList<>();
                        if (events.isArray()) {
                            for (JsonNode event : events) {
                                Map<String, Object> entry = new HashMap<>();
                                entry.put("type", event.has("type") ? event.get("type").asText() : "");
                                entry.put("createdAt", event.has("created_at") ? event.get("created_at").asText() : "");
                                JsonNode repo = event.has("repo") ? event.get("repo") : null;
                                entry.put("repo", repo != null && repo.has("name") ? repo.get("name").asText() : "");
                                activity.add(entry);
                            }
                        }
                        cp.setGithubRecentActivity(objectMapper.writeValueAsString(activity));
                    } else if (eventsResp.getStatusCode() == HttpStatus.FORBIDDEN) {
                        handleRateLimit(cp, eventsResp, "recent activity");
                    }
                } catch (Exception ignored) {}

                cp.setGithubLastFetched(LocalDateTime.now());
                codingProfileRepository.save(cp);
            } else if (userResp.getStatusCode() == HttpStatus.FORBIDDEN) {
                handleRateLimit(cp, userResp, "user profile");
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to fetch GitHub data: " + e.getMessage());
        }

        return cp;
    }

    /**
     * Extract the total submission count from a submitStats array of
     * { difficulty, count, submissions } nodes. Prefers the "All" entry's
     * `submissions` field (the true total attempts / accepted attempts),
     * otherwise sums the per-difficulty entries.
     */
    private int submissionCount(JsonNode nodes) {
        if (nodes == null || !nodes.isArray() || nodes.isEmpty()) return 0;
        JsonNode all = null;
        int sum = 0;
        for (JsonNode node : nodes) {
            if ("All".equalsIgnoreCase(node.path("difficulty").asText(""))) {
                all = node;
            } else {
                sum += node.has("submissions") ? node.get("submissions").asInt() : node.get("count").asInt();
            }
        }
        if (all != null) {
            return all.has("submissions") ? all.get("submissions").asInt() : all.get("count").asInt();
        }
        return sum;
    }

    /**
     * Scrape the total contribution count from a GitHub profile's public
     * contributions fragment (e.g. "1,234 contributions in the last year").
     * Returns -1 if the page could not be fetched or parsed.
     */
    private int scrapeGithubContributions(String username) {
        try {
            HttpHeaders h = new HttpHeaders();
            h.set("User-Agent", "Mozilla/5.0");
            HttpEntity<String> req = new HttpEntity<>(h);
            ResponseEntity<String> resp = restTemplate.exchange(
                    "https://github.com/users/" + username + "/contributions",
                    HttpMethod.GET,
                    req,
                    String.class
            );
            if (resp.getStatusCode() == HttpStatus.OK && resp.getBody() != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("([\\d,]+)\\s+contributions?\\s+in\\s+the\\s+last\\s+year")
                        .matcher(resp.getBody());
                if (m.find()) {
                    return Integer.parseInt(m.group(1).replace(",", ""));
                }
            }
        } catch (Exception e) {
            logger.warn("GitHub contributions scrape failed for {}: {}", username, e.getMessage());
        }
        return -1;
    }

    private void handleRateLimit(CodingProfile cp, ResponseEntity<String> response, String dataType) {
        String retryAfter = response != null ? response.getHeaders().getFirst("Retry-After") : "unknown";
        String rateLimitReset = response != null ? response.getHeaders().getFirst("X-RateLimit-Reset") : "unknown";
        logger.warn("GitHub API rate limit exceeded for {}. Retry-After: {}, Reset: {}. Returning cached data.",
                dataType, retryAfter, rateLimitReset);
    }
}
