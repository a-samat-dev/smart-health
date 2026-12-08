package kz.samat.smarthealth.userservice.controller;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.userservice.config.OpenApiConfig;
import kz.samat.smarthealth.userservice.model.dto.CreateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.CurrentUser;
import kz.samat.smarthealth.userservice.model.dto.ProfilePicture;
import kz.samat.smarthealth.userservice.model.dto.UpdateLanguageRequest;
import kz.samat.smarthealth.userservice.model.dto.UpdateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.UserResponse;
import kz.samat.smarthealth.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Signing up, and user accounts. Except for sign-up, sh-api-gateway checks the access token and passes the
 * caller's id in the X-User-Id header and their roles in X-User-Roles, so this service must only be reachable
 * through the gateway. Users manage their own account; administrators manage everyone's.
 */
@RestController
@RequestMapping(UserController.USERS_PATH)
@RequiredArgsConstructor
@Tag(name = "Users", description = "Signing up, and user accounts")
public class UserController {

    public static final String USERS_PATH = "/api/v1/users";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final UserService userService;

    @PostMapping
    @Operation(summary = "Sign up", description = "Creates an account as a PATIENT (the default) or a DOCTOR, in "
            + "role. An email has one of the two for good: patients cannot become doctors, and doctors do not book "
            + "appointments. Sign in afterwards with POST /api/v1/sessions.")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse user = userService.createUser(request);
        return ResponseEntity.created(URI.create(USERS_PATH + "/" + user.getId())).body(user);
    }

    @GetMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get a user's profile", description = "Your own, or anyone's for an administrator; "
            + "any other id gets 403.")
    public UserResponse getUser(@PathVariable UUID id,
                                @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return userService.getUser(id, new CurrentUser(currentUserId, roles));
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Update a user's profile", description = "Your own, or anyone's for an administrator; "
            + "any other id gets 403.")
    public UserResponse updateUser(@PathVariable UUID id,
                                   @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                   @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                   @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateUser(id, new CurrentUser(currentUserId, roles), request);
    }

    @PutMapping("/{id}/language")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Set a user's language", description = "EN or RU: the apps show it and notifications are "
            + "written in it. Your own, or anyone's for an administrator; any other id gets 403.")
    public UserResponse updateLanguage(@PathVariable UUID id,
                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                       @Valid @RequestBody UpdateLanguageRequest request) {
        return userService.updateLanguage(id, new CurrentUser(currentUserId, roles), request.getLanguage());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Delete a user's account", description = "Your own, or anyone's for an administrator; "
            + "any other id gets 403.")
    public void deleteUser(@PathVariable UUID id,
                           @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                           @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        userService.deleteUser(id, new CurrentUser(currentUserId, roles));
    }

    @PutMapping(value = "/{id}/profile-picture", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Set your profile picture",
            description = "Multipart with a JPEG, PNG or WebP image, at most 5 MB, in the \"file\" part. "
                    + "Replaces any earlier picture. Your own, or anyone's for an administrator; any other id gets 403.")
    public UserResponse updateProfilePicture(@PathVariable UUID id,
                                             @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                             @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                             @RequestPart("file") MultipartFile file) {
        return userService.updateProfilePicture(id, new CurrentUser(currentUserId, roles), file);
    }

    @GetMapping("/{id}/profile-picture")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get a user's profile picture", description = "Anyone signed in; 404 when the user has none.")
    public ResponseEntity<byte[]> getProfilePicture(@PathVariable UUID id) {
        ProfilePicture picture = userService.getProfilePicture(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(picture.contentType()))
                // A user can change their picture at any time, so browsers must check before reusing one.
                .cacheControl(CacheControl.noCache())
                .body(picture.content());
    }

    @DeleteMapping("/{id}/profile-picture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Remove your profile picture", description = "Your own, or anyone's for an administrator; "
            + "any other id gets 403.")
    public void deleteProfilePicture(@PathVariable UUID id,
                                     @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                     @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        userService.deleteProfilePicture(id, new CurrentUser(currentUserId, roles));
    }
}
