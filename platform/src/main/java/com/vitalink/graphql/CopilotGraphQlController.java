package com.vitalink.graphql;

import com.vitalink.copilot.CopilotAnswer;
import com.vitalink.copilot.CopilotService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.util.UUID;

@Controller
public class CopilotGraphQlController {
    private final CopilotService copilot;

    public CopilotGraphQlController(CopilotService copilot) { this.copilot = copilot; }

    @QueryMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public CopilotAnswer askCopilot(@Argument String question, @Argument UUID patientId, @Argument String engine) {
        if (question == null || question.isBlank() || question.length() > 2000)
            throw new IllegalArgumentException("Question must be 1-2000 characters");
        return copilot.ask(question, patientId, engine);
    }
}
