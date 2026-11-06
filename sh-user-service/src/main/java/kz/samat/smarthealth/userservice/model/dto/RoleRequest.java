package kz.samat.smarthealth.userservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.userservice.model.entity.Role;
import lombok.Data;

@Data
public class RoleRequest {

    @NotNull
    private Role role;
}
