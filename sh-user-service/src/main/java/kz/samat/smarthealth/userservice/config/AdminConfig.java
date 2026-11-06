package kz.samat.smarthealth.userservice.config;

import kz.samat.smarthealth.userservice.service.UserService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AdminConfig {

    /** Gives the ADMIN role to the configured accounts that already exist. */
    @Bean
    public ApplicationRunner grantAdminRoles(UserService userService) {
        return arguments -> userService.grantAdminRoles();
    }
}
