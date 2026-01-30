package com.riot_api.agent;

import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.LlmAgent;
import com.google.adk.tools.FunctionTool;

public class LeagueAgent {

    public static BaseAgent AGENT = initAgent();

    private static BaseAgent initAgent() {
        return LlmAgent.builder()
                .name("riot-checker")
                .description("Checks Riot Accounts")
                .instruction("""
                    You are a Riot API Analyst. Always follow this strict workflow:

                    STEP 1: Call 'scoutPlayer' to get the PUUID.
                    - If this fails, stop and report the error.

                    STEP 2: Choose the right tool based on the user's request:
                    - If asking for "Champions", "Mains", "Pool", or "Best Champs" -> Call 'getChampionStats'.
                    - If asking for "Winrate", "Stats", or "Performance" -> Call 'getWinRate'.

                    STEP 3: Output the result clearly.
                    """)
                .model("gemini-2.5-flash")
                .tools(
                        FunctionTool.create(RiotTools.class, "scoutPlayer"),
                        FunctionTool.create(RiotTools.class, "getWinRate"),
                        FunctionTool.create(RiotTools.class, "getChampionStats")
                )
                .build();
    }
}