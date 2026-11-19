package kz.samat.smarthealth.notificationservice.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.samat.smarthealth.notificationservice.config.OpenApiConfig;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderRequest;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderScope;
import kz.samat.smarthealth.notificationservice.service.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;

@RestController
@RequestMapping(ReminderController.PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Configured notifications", description = "Patient reminders, including upcoming AI reminders")
public class ReminderController {

    public static final String PATH = "/api/v1/notifications/reminders";
    private final ReminderService service;

    @GetMapping
    @Operation(summary = "List your configured notifications", description = "Pending reminders, earliest first; optionally group or filter by appointment.")
    public NotificationPageResponse list(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID userId,
            @Parameter(hidden = true) @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @RequestParam(required = false) UUID appointmentId,
            @RequestParam(defaultValue = "false") boolean groupByAppointment,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        ReminderService.requirePatient(roles);
        return service.list(userId, appointmentId, groupByAppointment, page, size);
    }

    @PostMapping
    @Operation(summary = "Create one reminder or a finite repeating series", description = "repeatUntil is inclusive in timeZone; repeatEveryDays defaults to 1. At most 1000 occurrences. An optional appointment must belong to you as its patient.")
    public ResponseEntity<List<NotificationResponse>> create(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID userId,
            @Parameter(hidden = true) @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @Valid @RequestBody ReminderRequest request) {
        ReminderService.requirePatient(roles);
        var created = service.create(userId, request);
        return ResponseEntity.created(URI.create(PATH + "/" + created.getFirst().getId())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit a configured notification", description = "For a series, explicitly choose scope ONE or SERIES (all remaining). Date/time and text change; the appointment stays fixed. Delivered occurrences are unchanged.")
    public List<NotificationResponse> update(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID userId,
            @Parameter(hidden = true) @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @RequestParam(required = false) ReminderScope scope,
            @Valid @RequestBody ReminderRequest request) {
        ReminderService.requirePatient(roles);
        return service.update(id, userId, scope, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a configured notification", description = "For a series, explicitly choose ONE or SERIES. Cancels delivery of the selected pending occurrences.")
    public void delete(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID userId,
            @Parameter(hidden = true) @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @RequestParam(required = false) ReminderScope scope) {
        ReminderService.requirePatient(roles);
        service.delete(id, userId, scope);
    }
}
