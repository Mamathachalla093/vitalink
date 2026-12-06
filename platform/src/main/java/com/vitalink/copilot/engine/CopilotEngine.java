package com.vitalink.copilot.engine;

import com.vitalink.copilot.CopilotAnswer;

import java.util.UUID;

/** Port: one question in, a grounded and cited answer out. Two adapters, chosen per request. */
public interface CopilotEngine {
    String name();
    CopilotAnswer ask(String question, UUID patientIdOrNull);
}
