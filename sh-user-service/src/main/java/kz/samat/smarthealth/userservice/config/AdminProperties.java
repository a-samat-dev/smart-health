package kz.samat.smarthealth.userservice.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param emails the accounts that get the ADMIN role, when they sign up or, if they already exist, when the
 *               service starts. The platform's first administrators are set here; there is no API that
 *               makes someone an admin.
 */
@ConfigurationProperties(prefix = "admin")
public record AdminProperties(List<String> emails) {

    public AdminProperties {
        emails = emails == null ? List.of() : emails;
    }
}
