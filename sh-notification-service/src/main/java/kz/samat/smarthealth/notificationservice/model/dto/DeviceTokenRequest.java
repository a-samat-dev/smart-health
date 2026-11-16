package kz.samat.smarthealth.notificationservice.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeviceTokenRequest {

    /** The Firebase Cloud Messaging registration token of the app on this phone. */
    @NotBlank
    @Size(max = 500)
    private String token;
}
