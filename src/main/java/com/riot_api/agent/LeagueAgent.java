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
                .instruction("Call scoutPlayer. Output the JSON result.")
                .model("gemini-2.5-flash")
                .tools(FunctionTool.create(RiotTools.class, "scoutPlayer"))
                .build();
    }
}