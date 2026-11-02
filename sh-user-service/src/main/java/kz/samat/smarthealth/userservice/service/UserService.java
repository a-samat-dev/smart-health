package kz.samat.smarthealth.userservice.service;

import java.util.UUID;

import kz.samat.smarthealth.userservice.exception.BadRequestException;
import kz.samat.smarthealth.userservice.exception.EmailAlreadyExistsException;
import kz.samat.smarthealth.userservice.exception.ForbiddenException;
import kz.samat.smarthealth.userservice.exception.ProfilePictureNotFoundException;
import kz.samat.smarthealth.userservice.exception.UserNotFoundException;
import kz.samat.smarthealth.userservice.model.dto.CreateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.ProfilePicture;
import kz.samat.smarthealth.userservice.model.dto.UpdateUserRequest;
import kz.samat.smarthealth.userservice.model.dto.UserResponse;
import kz.samat.smarthealth.userservice.model.entity.User;
import kz.samat.smarthealth.userservice.model.entity.UserType;
import kz.samat.smarthealth.userservice.repository.UserRepository;
import kz.samat.smarthealth.userservice.util.EmailUtils;
import kz.samat.smarthealth.userservice.util.ImageUtils;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ModelMapper modelMapper;
    private final ProfilePictureStorageService profilePictureStorageService;

    /** Signs the user up. */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = EmailUtils.normalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        User user = modelMapper.map(request, User.class);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        // Flushing sets createdAt and updatedAt before the response is built.
        return toResponse(userRepository.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(UUID id, UUID currentUserId) {
        return toResponse(findOwnUser(id, currentUserId));
    }

    @Transactional
    public UserResponse updateUser(UUID id, UUID currentUserId, UpdateUserRequest request) {
        User user = findOwnUser(id, currentUserId);
        modelMapper.map(request, user);
        // Flushing sets updatedAt before the response is built.
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** For other services: any user's profile, without the ownership check. */
    @Transactional(readOnly = true)
    public UserResponse getAnyUser(UUID id) {
        return toResponse(findUser(id));
    }

    /** For sh-doctor-service, which makes a user a doctor once their doctor profile is saved. */
    @Transactional
    public UserResponse updateType(UUID id, UserType type) {
        User user = findUser(id);
        user.setType(type);
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** Deletes the user; the database removes their sessions with them. */
    @Transactional
    public void deleteUser(UUID id, UUID currentUserId) {
        User user = findOwnUser(id, currentUserId);
        userRepository.delete(user);
        if (user.getProfilePictureType() != null) {
            profilePictureStorageService.delete(id);
        }
    }

    /** Sets or replaces the user's profile picture: a JPEG, PNG or WebP image. */
    @Transactional
    public UserResponse updateProfilePicture(UUID id, UUID currentUserId, MultipartFile file) {
        User user = findOwnUser(id, currentUserId);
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
    public void deleteProfilePicture(UUID id, UUID currentUserId) {
        User user = findOwnUser(id, currentUserId);
        if (user.getProfilePictureType() == null) {
            throw new ProfilePictureNotFoundException(id);
        }
        profilePictureStorageService.delete(id);
        user.setProfilePictureType(null);
    }

    /** Users can only see and change their own account. */
    private User findOwnUser(UUID id, UUID currentUserId) {
        if (!id.equals(currentUserId)) {
            throw new ForbiddenException("You can only access your own account");
        }
        return findUser(id);
    }

    private UserResponse toResponse(User user) {
        UserResponse response = modelMapper.map(user, UserResponse.class);
        response.setHasProfilePicture(user.getProfilePictureType() != null);
        return response;
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
