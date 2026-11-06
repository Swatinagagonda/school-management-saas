package com.schoolmanagement.homework;

import com.schoolmanagement.homework.dto.HomeworkDtos.AlertSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The evening homework message, on the Parent alerts settings page: on or off, the channel, the time. */
@RestController
@RequestMapping("/api/v1/messaging/settings/homework")
@PreAuthorize("hasAuthority('messaging:manage')")
@Tag(name = "Parent alerts", description = "The evening homework message")
public class HomeworkAlertSettingsController {

    private final HomeworkAlertService alerts;

    public HomeworkAlertSettingsController(HomeworkAlertService alerts) {
        this.alerts = alerts;
    }

    @GetMapping
    @Operation(summary = "The evening homework message: on or off, channel, time")
    public ResponseEntity<AlertSettings> settings() {
        return ResponseEntity.ok(alerts.settings());
    }

    @PutMapping
    @Operation(summary = "Change the evening homework message")
    public ResponseEntity<AlertSettings> update(@Valid @RequestBody AlertSettings request) {
        return ResponseEntity.ok(alerts.updateSettings(request));
    }
}
