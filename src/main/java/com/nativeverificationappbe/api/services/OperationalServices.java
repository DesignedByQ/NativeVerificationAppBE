package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.DocumentDTO;
import com.nativeverificationappbe.api.models.DocumentEntity;
import com.nativeverificationappbe.api.models.UserCredentialsEntity;
import com.nativeverificationappbe.api.models.VerificationRequestEntity;

import java.util.Map;

public interface OperationalServices {

    Boolean uploadDocument(DocumentDTO documentDTO, String user_id);

    void verifyUserDocBeforePersisting(DocumentDTO documentDTO, DocumentEntity userDocs);

    UserCredentialsEntity getUserCredentials(String user_id);

    Integer updateConfidenceScore(Long userId);

    Map<String,String> getUserDocuments(String user);
}
