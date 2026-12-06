package com.nativeverificationappbe.api.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserDetailsDTO {

    //Outgoing only
    private Long accountId;
    private String email;
    private String phone;
    private String firstName;
    private String middleName;
    private String lastName;
    private String dob;
    private String gender;
    private String nin;
    private String internalRequestId;
    private String message;
    private Integer confidenceScore;

}
