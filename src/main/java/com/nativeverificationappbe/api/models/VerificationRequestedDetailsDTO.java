package com.nativeverificationappbe.api.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class VerificationRequestedDetailsDTO {

    //Incoming
    @NotNull(message = "Account ID is required")
    @Positive(message = "Account ID must be greater than 0")
    private Long userAccountId;

    @NotNull(message = "Vendor ID is required")
    @Positive(message = "Vendor ID must be positive")
    private Long vendorId;

    @NotBlank(message = "Vendor Name is required")
    private String vendorName;

    //Vendor sends to us from their systems
    private String vendorTransactionId;

    @NotEmpty(message = "The request list cannot be empty")
    private List<RequestList> vendorRequestList;

    //Outgoing - Only account id is received in the req and the UserDetailsDTO contains returns the DB values
    private String internalRequestId;

}
