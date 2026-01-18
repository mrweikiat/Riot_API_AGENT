package com.riot_api.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.tools.Annotations.Schema;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class RiotTools {

    private static final String API_KEY = System.getenv("RIOT_API_KEY");
    private static final String ROUTE_REGION = "asia";

    private static final OkHttpClient client = new OkHttpClient();
    private static final ObjectMapper mapper = new ObjectMapper();

    @Schema(description = "Checks if a Riot Account exists.")
    public static Map<String, String> scoutPlayer(
            @Schema(name = "gameName", description = "Riot ID Name") String gameName,
            @Schema(name = "tagLine", description = "Riot ID Tag") String tagLine
    ) {
        if (API_KEY == null || API_KEY.isEmpty()) return Map.of("error", "Key Missing");

        try {
            String cleanTag = tagLine.replace("#", "").trim();
            String cleanName = gameName.trim();

            String safeName = URLEncoder.encode(cleanName, StandardCharsets.UTF_8);
            String safeTag = URLEncoder.encode(cleanTag, StandardCharsets.UTF_8);

            System.out.println("DEBUG: Checking -> " + safeName + " #" + safeTag);

            String url = String.format("https://%s.api.riotgames.com/riot/account/v1/accounts/by-riot-id/%s/%s",
                    ROUTE_REGION, safeName, safeTag);

            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("X-Riot-Token", API_KEY)
                    .build();

            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    return Map.of("error", "Riot Error " + response.code());
                }
                JsonNode data = mapper.readTree(response.body().string());
                return Map.of(
                        "status", "VERIFIED",
                        "puuid", data.get("puuid").asText()
                );
            }
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }
}