package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.*;

import java.util.Map;

public interface OperationalServices {

    Boolean uploadDocument(DocumentDTO documentDTO, String user_id);

    void verifyUserDocBeforePersisting(DocumentDTO documentDTO, DocumentEntity userDocs);

    UserCredentialsEntity getUserCredentials(String user_id);

    Integer updateConfidenceScore(Long userId);

    Map<String,String> getUserDocuments(String user);

    //token is retrieved from db then sent to expo to send notification to user
    Map<String, Object> sendVerificationPrompt(VerificationRequestedDetailsDTO vendorReq, VerificationRequestEntity verifiedUser);

    Boolean updateRequestStatus(VendorVerificationStatusDTO vendorVerificationStatus, String user_id);

    Map<String, Object> didUserApproveNotification(String requestId, VerificationRequestedDetailsDTO verificationRequestedDetailsDTO);

    Boolean saveExpoToken(ExpoTokenDTO expoTokenDTO, String user_id);
}
