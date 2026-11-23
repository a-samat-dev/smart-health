package kz.samat.smarthealth.userservice.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import kz.samat.smarthealth.userservice.config.AdminProperties;
import kz.samat.smarthealth.userservice.exception.BadRequestException;
import kz.samat.smarthealth.userservice.exception.EmailAlreadyExistsException;
import kz.samat.smarthealth.userservice.exception.ForbiddenException;
import kz.samat.smarthealth.userservice.exception.ProfilePictureNotFoundException;
import kz.samat.smarthealth.userservice.exception.RoleConflictException;
import kz.samat.smarthealth.userservice.exception.UserNotFoundException;
import kz.samat.smarthealth.userservice.model.dto.CreateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.CurrentUser;
import kz.samat.smarthealth.userservice.model.dto.ProfilePicture;
import kz.samat.smarthealth.userservice.model.dto.UpdateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.UserResponse;
import kz.samat.smarthealth.userservice.model.entity.Language;
import kz.samat.smarthealth.userservice.model.entity.Role;
import kz.samat.smarthealth.userservice.model.entity.User;
import kz.samat.smarthealth.userservice.model.entity.UserType;
import kz.samat.smarthealth.userservice.repository.UserRepository;
import kz.samat.smarthealth.userservice.util.AgeUtils;
import kz.samat.smarthealth.userservice.util.EmailUtils;
import kz.samat.smarthealth.userservice.util.ImageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ModelMapper modelMapper;
    private final ProfilePictureStorageService profilePictureStorageService;
    private final AdminProperties adminProperties;
    private final GuardianshipService guardianshipService;

    /** Signs the user up as a patient, or as an administrator when their email is configured as one. */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = EmailUtils.normalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        User user = modelMapper.map(request, User.class);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setLanguage(request.getLanguage() == null ? Language.RU : request.getLanguage());
        user.getRoles().add(adminEmails().contains(email) ? Role.ADMIN : Role.PATIENT);
        // Flushing sets createdAt and updatedAt before the response is built.
        return toResponse(userRepository.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(UUID id, CurrentUser currentUser) {
        return toResponse(findManagedUser(id, currentUser));
    }

    @Transactional
    public UserResponse updateUser(UUID id, CurrentUser currentUser, UpdateUserRequest request) {
        User user = findManagedUser(id, currentUser);
        // Otherwise a dependent could make themselves an adult and book without their guardians.
        if (!Objects.equals(user.getDateOfBirth(), request.getDateOfBirth()) && !currentUser.isAdmin()
                && guardianshipService.isDependent(id)) {
            throw new ForbiddenException("Dependents cannot change their date of birth");
        }
        modelMapper.map(request, user);
        // Flushing sets updatedAt before the response is built.
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** Changes only the language, so the apps can switch it without sending the whole profile. */
    @Transactional
    public UserResponse updateLanguage(UUID id, CurrentUser currentUser, Language language) {
        User user = findManagedUser(id, currentUser);
        user.setLanguage(language);
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** For other services: any user's profile, without the ownership check. */
    @Transactional(readOnly = true)
    public UserResponse getAnyUser(UUID id) {
        return toResponse(findUser(id));
    }

    /** For other services: the dependent's accepted guardians, who act for them. */
    @Transactional(readOnly = true)
    public List<UserResponse> getGuardians(UUID dependentId) {
        findUser(dependentId);
        return userRepository.findGuardians(dependentId).stream().map(this::toResponse).toList();
    }

    /** For sh-doctor-service, which makes a user a doctor once their doctor profile is saved. */
    @Transactional
    public UserResponse updateType(UUID id, UserType type) {
        return type == UserType.DOCTOR ? addRole(id, Role.DOCTOR) : removeRole(id, Role.DOCTOR);
    }

    /**
     * For other services, such as sh-clinic-service, which makes a user a clinic admin. Adding a role twice is
     * fine, and so is adding PATIENT to a doctor, who is one already; an administrator holds no other role.
     * Patients under 18 and dependents cannot become doctors or clinic admins.
     */
    @Transactional
    public UserResponse addRole(UUID id, Role role) {
        User user = findUser(id);
        if (!user.getRoles().contains(role) && !canAdd(user, role)) {
            throw new RoleConflictException();
        }
        if ((role == Role.DOCTOR || role == Role.CLINIC_ADMIN) && !user.getRoles().contains(role)
                && (AgeUtils.isMinor(user.getDateOfBirth()) || guardianshipService.isDependent(id))) {
            throw new ForbiddenException("Patients under 18 and dependents cannot become doctors or clinic admins");
        }
        user.getRoles().add(role);
        keepPatientRole(user);
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** Removing DOCTOR or ADMIN leaves a patient; every user but an administrator stays one. */
    @Transactional
    public UserResponse removeRole(UUID id, Role role) {
        User user = findUser(id);
        user.getRoles().remove(role);
        keepPatientRole(user);
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** Gives the ADMIN role to the configured accounts that exist, except doctors and clinic admins. */
    @Transactional
    public void grantAdminRoles() {
        adminEmails().forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
            if (canAdd(user, Role.ADMIN)) {
                user.getRoles().add(Role.ADMIN);
                keepPatientRole(user);
            } else {
                log.warn("{} is a doctor or a clinic admin, so it is not made an administrator", email);
            }
        }));
    }

    /** Deletes the user; the database removes their sessions with them. */
    @Transactional
    public void deleteUser(UUID id, CurrentUser currentUser) {
        User user = findManagedUser(id, currentUser);
        userRepository.delete(user);
        if (user.getProfilePictureType() != null) {
            profilePictureStorageService.delete(id);
        }
    }

    /** Sets or replaces the user's profile picture: a JPEG, PNG or WebP image. */
    @Transactional
    public UserResponse updateProfilePicture(UUID id, CurrentUser currentUser, MultipartFile file) {
        User user = findManagedUser(id, currentUser);
        String contentType = ImageUtils.imageType(file)
                .orElseThrow(() -> new BadRequestException("The profile picture must be a JPEG, PNG or WebP image"));
        profilePictureStorageService.store(id, file, contentType);
        user.setProfilePictureType(contentType);
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** Anyone signed in can see a user's picture, such as a doctor's in the list of doctors. */
    @Transactional(readOnly = true)
    public ProfilePicture getProfilePicture(UUID id) {
        String contentType = findUser(id).getProfilePictureType();
        if (contentType == null) {
            throw new ProfilePictureNotFoundException(id);
        }
        return new ProfilePicture(profilePictureStorageService.read(id), contentType);
    }

    @Transactional
    public void deleteProfilePicture(UUID id, CurrentUser currentUser) {
        User user = findManagedUser(id, currentUser);
        if (user.getProfilePictureType() == null) {
            throw new ProfilePictureNotFoundException(id);
        }
        profilePictureStorageService.delete(id);
        user.setProfilePictureType(null);
    }

    /** Users can only see and change their own account; administrators manage everyone's. */
    private User findManagedUser(UUID id, CurrentUser currentUser) {
        if (!id.equals(currentUser.id()) && !currentUser.isAdmin()) {
            throw new ForbiddenException("You can only access your own account");
        }
        return findUser(id);
    }

    private UserResponse toResponse(User user) {
        UserResponse response = modelMapper.map(user, UserResponse.class);
        response.setMinor(AgeUtils.isMinor(user.getDateOfBirth()));
        response.setHasProfilePicture(user.getProfilePictureType() != null);
        response.setType(user.getRoles().contains(Role.DOCTOR) ? UserType.DOCTOR : UserType.CLIENT);
        response.setRoles(user.getRoles().stream().sorted().toList());
        return response;
    }

    /**
     * An administrator only administers: they cannot also be a patient, a doctor or a clinic admin. A patient can
     * become one, and stops being a patient; a doctor or a clinic admin cannot.
     */
    private static boolean canAdd(User user, Role role) {
        Set<Role> roles = user.getRoles();
        return role == Role.ADMIN
                ? roles.stream().allMatch(held -> held == Role.ADMIN || held == Role.PATIENT)
                : !roles.contains(Role.ADMIN);
    }

    /**
     * Every user but an administrator is a patient: they hold PATIENT, or DOCTOR, which allows everything PATIENT
     * does and so takes its place.
     */
    private static void keepPatientRole(User user) {
        Set<Role> roles = user.getRoles();
        if (roles.contains(Role.ADMIN) || roles.contains(Role.DOCTOR)) {
            roles.remove(Role.PATIENT);
        } else {
            roles.add(Role.PATIENT);
        }
    }

    private List<String> adminEmails() {
        return adminProperties.emails().stream().map(EmailUtils::normalize).toList();
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
