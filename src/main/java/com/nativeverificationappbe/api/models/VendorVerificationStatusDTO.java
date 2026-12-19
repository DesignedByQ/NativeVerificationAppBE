package com.nativeverificationappbe.api.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class VendorVerificationStatusDTO {

    @NotBlank(message = "Request ID is required")
    private String requestId;

    @NotNull(message = "Approval decision is required")
    private Boolean status;

    private String userId;

}
