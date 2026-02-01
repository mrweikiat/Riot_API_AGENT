package com.riot_api.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.tools.Annotations.Schema;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class RiotTools {

    private static final String API_KEY = System.getenv("RIOT_API_KEY");

    // REGIONS: 'asia' for Accounts, 'sea' for Match Data (SG/MY/VN/PH)
    private static final String REGION_ACCOUNT = "asia";
    private static final String REGION_MATCH = "sea";

    private static final OkHttpClient client = new OkHttpClient();
    private static final ObjectMapper mapper = new ObjectMapper();

    /**
     * Function to check if an input is a valid riot account.
     *
     * @param gameName ID of a riot player
     * @param tagLine Tag line of a riot player (eg.: #ic2)
     * @return a valid PUUID of a valid riot acoount.
     */
    @Schema(description = "Checks if a Riot Account exists and returns its PUUID.")
    public static Map<String, String> scoutPlayer(
            @Schema(name = "gameName", description = "Riot ID Name") String gameName,
            @Schema(name = "tagLine", description = "Riot ID Tag") String tagLine
    ) {
        if (API_KEY == null) return Map.of("error", "Key Missing");
        try {
            String safeName = URLEncoder.encode(gameName.trim(), StandardCharsets.UTF_8);
            String safeTag = URLEncoder.encode(tagLine.replace("#", "").trim(), StandardCharsets.UTF_8);
            String url = String.format("https://%s.api.riotgames.com/riot/account/v1/accounts/by-riot-id/%s/%s",
                    REGION_ACCOUNT, safeName, safeTag);
            JsonNode data = callApi(url);
            return Map.of("puuid", data.get("puuid").asText());
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }

    /**
     * Function to get a win rate in percentage of a particular player with a valid PUUID.
     *
     * @param puuid Unique id of a riot player.
     * @return Map of the total games played, wins, loses and win rate.
     */
    @Schema(description = "Calculates overall winrate from the last 50 matches.")
    public static Map<String, String> getWinRate(
            @Schema(name = "puuid", description = "The player's PUUID") String puuid
    ) {
        if (API_KEY == null) return Map.of("error", "Key Missing");

        try {
            // 1. Get List of last 50 Match IDs
            String listUrl = String.format(
                    "https://%s.api.riotgames.com/lol/match/v5/matches/by-puuid/%s/ids?start=0&count=50",
                    REGION_MATCH, puuid);

            JsonNode matchIds = callApi(listUrl);
            if (!matchIds.isArray()) return Map.of("error", "No matches found");

            int wins = 0;
            int total = 0;
            int limit = Math.min(matchIds.size(), 50);

            System.out.println("DEBUG: Calculating Winrate over " + limit + " matches...");

            // 2. Loop through every match
            for (int i = 0; i < limit; i++) {
                String matchId = matchIds.get(i).asText();
                String detailUrl = String.format("https://%s.api.riotgames.com/lol/match/v5/matches/%s",
                        REGION_MATCH, matchId);

                try {
                    JsonNode match = callApi(detailUrl);

                    // 3. Find our player in the participants list
                    for (JsonNode p : match.get("info").get("participants")) {
                        if (p.get("puuid").asText().equals(puuid)) {
                            if (p.get("win").asBoolean()) wins++;
                            total++;
                            break;
                        }
                    }
                } catch (Exception e) {
                    System.out.println("Skipped match " + matchId + ": " + e.getMessage());
                }

                // SAFETY: Sleep 50ms to respect rate limit (20 req/sec)
                Thread.sleep(100);
            }

            double winrate = total > 0 ? (double) wins / total * 100 : 0;

            return Map.of(
                    "total_analyzed", String.valueOf(total),
                    "wins", String.valueOf(wins),
                    "losses", String.valueOf(total - wins),
                    "winrate", String.format("%.1f%%", winrate)
            );

        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }

    /**
     * Function to get a player's most played champion and their winrates
     *
     * @param puuid Unique id of a valid riot account.
     * @return List of champions and their respective win rates in descending order.
     */
    @Schema(description = "Analyzes the last 50 matches to find most played champions and their winrates.")
    public static Map<String, String> getChampionStats(
            @Schema(name = "puuid", description = "The player's PUUID") String puuid
    ) {
        if (API_KEY == null) return Map.of("error", "Key Missing");

        try {
            // 1. Fetch Last 50 Match IDs
            String listUrl = String.format(
                    "https://%s.api.riotgames.com/lol/match/v5/matches/by-puuid/%s/ids?start=0&count=50",
                    REGION_MATCH, puuid);

            JsonNode matchIds = callApi(listUrl);
            if (!matchIds.isArray()) return Map.of("error", "No matches found");

            // Store stats: "Ahri" -> {played: 5, wins: 3}
            Map<String, ChampStat> stats = new HashMap<>();
            int totalGames = 0;
            int limit = Math.min(matchIds.size(), 50);

            System.out.println("DEBUG: Breaking down champions for " + limit + " matches...");

            // 2. Analyze Matches
            for (int i = 0; i < limit; i++) {
                String matchId = matchIds.get(i).asText();
                String detailUrl = String.format("https://%s.api.riotgames.com/lol/match/v5/matches/%s",
                        REGION_MATCH, matchId);

                try {
                    JsonNode match = callApi(detailUrl);
                    for (JsonNode p : match.get("info").get("participants")) {
                        if (p.get("puuid").asText().equals(puuid)) {
                            String champName = p.get("championName").asText();
                            boolean won = p.get("win").asBoolean();

                            stats.putIfAbsent(champName, new ChampStat());
                            stats.get(champName).add(won);
                            totalGames++;
                            break;
                        }
                    }
                } catch (Exception e) {
                    System.out.println("Skipped: " + e.getMessage());
                }
                Thread.sleep(100); // Safety throttle
            }

            // 3. Format & Sort Results (Most played first)
            List<Map.Entry<String, ChampStat>> sortedList = new ArrayList<>(stats.entrySet());
            sortedList.sort((a, b) -> b.getValue().played - a.getValue().played);

            StringBuilder report = new StringBuilder();
            report.append(String.format("Analysis of %d games:\n", totalGames));

            for (Map.Entry<String, ChampStat> entry : sortedList) {
                String name = entry.getKey();
                ChampStat s = entry.getValue();
                double wr = (double) s.wins / s.played * 100;
                // Output format: "Ahri: 12 games (60.0% WR)"
                report.append(String.format("- %s: %d games (%.1f%% WR)\n", name, s.played, wr));
            }

            return Map.of("report", report.toString());

        } catch (Exception e) {
            e.printStackTrace();
            return Map.of("error", e.getMessage());
        }
    }

    // Helper Class for counting
    static class ChampStat {
        int played = 0;
        int wins = 0;
        void add(boolean win) {
            played++;
            if (win) wins++;
        }
    }

    private static JsonNode callApi(String url) throws IOException {
        Request request = new Request.Builder().url(url).addHeader("X-Riot-Token", API_KEY).build();

        int maxRetries = 3;
        for (int i = 0; i < maxRetries; i++) {
            try (Response response = client.newCall(request).execute()) {

                // CASE 1: Rate Limit Hit (429) -> Wait and Retry
                if (response.code() == 429) {
                    System.out.println("WARN: Rate limit hit (429). Cooling down...");

                    // Riot tells us how long to wait in the "Retry-After" header
                    String retryHeader = response.header("Retry-After");
                    int waitSeconds = (retryHeader != null) ? Integer.parseInt(retryHeader) : 10; // Default 10s if missing

                    try {
                        // Wait the required time + small buffer
                        Thread.sleep((waitSeconds * 1000L) + 500);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    continue; // Loop back and try again
                }

                // CASE 2: Success
                if (response.isSuccessful()) {
                    return mapper.readTree(response.body().string());
                }

                // CASE 3: Other Errors (404, 403, 500)
                throw new IOException("HTTP " + response.code());
            }
        }
        throw new IOException("API failed after " + maxRetries + " retries due to Rate Limits.");
    }
}