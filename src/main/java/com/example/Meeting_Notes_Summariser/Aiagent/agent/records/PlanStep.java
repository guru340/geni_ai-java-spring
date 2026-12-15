package com.example.Meeting_Notes_Summariser.Aiagent.agent.records;

import java.util.List;

record PlanStep(int step, String goal, String toolHint, List<String> targets) {}