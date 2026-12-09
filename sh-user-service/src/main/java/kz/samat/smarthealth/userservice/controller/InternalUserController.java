package kz.samat.smarthealth.userservice.controller;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.userservice.model.dto.RoleRequest;
import kz.samat.smarthealth.userservice.model.dto.UpdateUserTypeRequest;
import kz.samat.smarthealth.userservice.model.dto.UserResponse;
import kz.samat.smarthealth.userservice.model.entity.Role;
import kz.samat.smarthealth.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * For the other services, such as sh-doctor-service and sh-appointment-service, which call it directly.
 * sh-api-gateway refuses these paths, so clients cannot reach them; that is also why they are left out
 * of the API docs.
 */
@Hidden
@Validated
@RestController
@RequestMapping(InternalUserController.INTERNAL_USERS_PATH)
@RequiredArgsConstructor
public class InternalUserController {

    public static final String INTERNAL_USERS_PATH = "/internal/v1/users";

    /** The most ids one lookup takes, such as a page of 100 appointments. */
    static final int MAX_IDS = 200;

    private final UserService userService;

    @GetMapping("/{id}")
    public UserResponse getUser(@PathVariable UUID id) {
        return userService.getAnyUser(id);
    }

    /**
     * The users with these ids, in any order, leaving out unknown ones: for showing the names of many users at
     * once, such as the patients in a list of appointments.
     */
    @GetMapping
    public List<UserResponse> getUsers(@RequestParam @Size(max = MAX_IDS) Set<UUID> ids) {
        return userService.getAnyUsers(ids);
    }

    /** The user's accepted guardians, who act for them; empty for anyone who is not a dependent. */
    @GetMapping("/{id}/guardians")
    public List<UserResponse> getGuardians(@PathVariable UUID id) {
        return userService.getGuardians(id);
    }

    @PutMapping("/{id}/type")
    public UserResponse updateType(@PathVariable UUID id, @Valid @RequestBody UpdateUserTypeRequest request) {
        return userService.updateType(id, request.getType());
    }

    /** Gives the user a role, such as CLINIC_ADMIN; giving one they have changes nothing. */
    @PostMapping("/{id}/roles")
    public UserResponse addRole(@PathVariable UUID id, @Valid @RequestBody RoleRequest request) {
        return userService.addRole(id, request.getRole());
    }

    @DeleteMapping("/{id}/roles/{role}")
    public UserResponse removeRole(@PathVariable UUID id, @PathVariable Role role) {
        return userService.removeRole(id, role);
    }
}
