package kz.samat.smarthealth.userservice.controller;

import java.util.UUID;

import kz.samat.smarthealth.userservice.TestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.userservice.TestUsers.createUser;
import static kz.samat.smarthealth.userservice.TestUsers.field;
import static kz.samat.smarthealth.userservice.TestUsers.uniqueEmail;
import static kz.samat.smarthealth.userservice.controller.UserController.USER_ID_HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ProfilePictureTest {

    /** The first bytes of a PNG file are all the service checks. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3, 4};

    @Autowired
    private MockMvc mvc;

    private String userId;

    @BeforeEach
    void createAccount() throws Exception {
        userId = field(createUser(mvc, uniqueEmail()), "id");
    }

    @Test
    void canBeUploadedAndSeenByAnyoneSignedIn() throws Exception {
        upload(userId, userId, "photo.png", PNG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfilePicture").value(true));

        mvc.perform(get("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(PNG));
        mvc.perform(get("/api/v1/users/{id}", userId).header(USER_ID_HEADER, userId))
                .andExpect(jsonPath("$.hasProfilePicture").value(true));
    }

    @Test
    void isMissingUntilUploaded() throws Exception {
        mvc.perform(get("/api/v1/users/{id}", userId).header(USER_ID_HEADER, userId))
                .andExpect(jsonPath("$.hasProfilePicture").value(false));
        mvc.perform(get("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, userId))
                .andExpect(status().isNotFound());
    }

    @Test
    void canBeChangedOnlyByItsUser() throws Exception {
        upload(userId, UUID.randomUUID().toString(), "photo.png", PNG).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    /** The content is checked, not the file name or the content type the browser sends. */
    @Test
    void mustBeAnImage() throws Exception {
        upload(userId, userId, "photo.png", "%PDF-1.4 not an image".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The profile picture must be a JPEG, PNG or WebP image"));
    }

    @Test
    void canBeRemoved() throws Exception {
        upload(userId, userId, "photo.png", PNG).andExpect(status().isOk());

        mvc.perform(delete("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, userId))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, userId))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/users/{id}/profile-picture", userId).header(USER_ID_HEADER, userId))
                .andExpect(status().isNotFound());
    }

    private ResultActions upload(String id, String currentUserId, String fileName, byte[] bytes) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/v1/users/{id}/profile-picture", id)
                .file(new MockMultipartFile("file", fileName, "image/png", bytes))
                .header(USER_ID_HEADER, currentUserId));
    }
}
