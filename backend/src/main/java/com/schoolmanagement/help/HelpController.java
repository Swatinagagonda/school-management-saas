package com.schoolmanagement.help;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/help")
@Tag(name = "Help", description = "The app's own guide")
public class HelpController {

    private final HelpGuide guide;

    public HelpController(HelpGuide guide) {
        this.guide = guide;
    }

    @GetMapping("/guide")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Every how-to entry in the guide")
    public List<HelpGuide.Entry> guide() {
        return guide.entries();
    }
}
