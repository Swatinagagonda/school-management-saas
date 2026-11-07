package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiStatus;
import com.schoolmanagement.ai.dto.AiDtos.AiUsageEntry;
import com.schoolmanagement.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "AI assistant", description = "On or off per school, a monthly limit, and a log without any text")
public class AiController {

    private final AiService ai;

    public AiController(AiService ai) {
        this.ai = ai;
    }

    @GetMapping("/ai/status")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Whether the AI buttons show, and how many requests are left this month")
    public AiStatus status() {
        return ai.status();
    }

    @GetMapping("/settings/ai")
    @PreAuthorize("hasAuthority('ai:configure')")
    @Operation(summary = "The school's AI settings and this month's use")
    public AiStatus settings() {
        return ai.status();
    }

    @PutMapping("/settings/ai")
    @PreAuthorize("hasAuthority('ai:configure')")
    @Operation(summary = "Switch the AI on or off and set the monthly limit")
    public AiStatus change(@Valid @RequestBody AiSettingsRequest request) {
        return ai.change(request);
    }

    @GetMapping("/settings/ai/usage")
    @PreAuthorize("hasAuthority('ai:configure')")
    @Operation(summary = "The AI log, newest first: who, what for, how much, how it ended -- never the text")
    public PageResponse<AiUsageEntry> usage(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return ai.log(page, size);
    }
}
