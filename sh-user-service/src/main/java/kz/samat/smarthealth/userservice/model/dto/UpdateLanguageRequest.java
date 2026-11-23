package kz.samat.smarthealth.userservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.userservice.model.entity.Language;
import lombok.Data;

@Data
public class UpdateLanguageRequest {

    @NotNull
    private Language language;
}
