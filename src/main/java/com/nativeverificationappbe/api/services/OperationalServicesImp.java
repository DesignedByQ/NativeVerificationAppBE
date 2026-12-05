package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.*;
import com.nativeverificationappbe.api.repos.DocumentRepo;
import com.nativeverificationappbe.api.repos.UserCredRepo;
import com.nativeverificationappbe.api.repos.VerificationRepo;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OperationalServicesImp implements OperationalServices{

    private static final Logger logger =  LoggerFactory.getLogger(OperationalServicesImp.class);

    private final DocumentRepo documentRepo;

    private final UserCredRepo userCredRepo;

    private final VerificationRepo verificationRepo;

    private final WebClient webClient = WebClient.builder()
            .baseUrl("https://api.prembly.com")
            .build();

    @Value("${app.api-Key:}")
    private String getApiKey;

    @Override
    @Transactional
    public Boolean uploadDocument(DocumentDTO documentDTO, String user_id) {

        Long userId = Long.parseLong(user_id);

        DocumentEntity userDocs = documentRepo.findUserByAccountId(userId);

        if (userDocs == null) {

            userDocs = new DocumentEntity();
            userDocs.setUserCredentialsEntity(userCredRepo.getReferenceById(userId));

        }

        //Update IDs
        if (documentDTO.getDocumentType() == null) {
            throw new IllegalArgumentException("Document type cannot be null.");
        }

        // 2. Handle document types dynamically
        switch (documentDTO.getDocumentType()) {
            case "NATIONAL_ID" -> {
                validateExpiration(documentDTO, userDocs, documentDTO.getDocumentType());
                documentDTO.setDocumentType("ID");
                try {
                    verifyUserDocBeforePersisting(documentDTO, userDocs);
                    userDocs.setNationalDocNumber(documentDTO.getDocumentNumber());
                    userDocs.setNationalDocImage(documentDTO.getDocumentImage());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            case "VOTERS_CARD" -> {
                validateExpiration(documentDTO, userDocs, documentDTO.getDocumentType());
                userDocs.setVotersDocNumber(documentDTO.getDocumentNumber());
                userDocs.setVotersDocImage(documentDTO.getDocumentImage());
            }
            case "DRIVERS_LICENSE" -> {
                validateExpiration(documentDTO, userDocs, documentDTO.getDocumentType());
                documentDTO.setDocumentType("DL");
                try {
                    verifyUserDocBeforePersisting(documentDTO, userDocs);
                    userDocs.setDriversDocNumber(documentDTO.getDocumentNumber());
                    userDocs.setDriversDocImage(documentDTO.getDocumentImage());
                    userDocs.setDriversDocExpiry(documentDTO.getDocumentExpiration());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            case "PASSPORT" -> {
                validateExpiration(documentDTO, userDocs, documentDTO.getDocumentType());
                documentDTO.setDocumentType("PP");
                try {
                    verifyUserDocBeforePersisting(documentDTO, userDocs);
                    userDocs.setPassportDocNumber(documentDTO.getDocumentNumber());
                    userDocs.setPassportDocImage(documentDTO.getDocumentImage());
                    userDocs.setPassportDocExpiry(documentDTO.getDocumentExpiration());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            default -> throw new IllegalArgumentException("Unsupported document type: " + documentDTO.getDocumentType());
        }

        // 3. Single save call
        DocumentEntity savedEntity = documentRepo.save(userDocs);

        logger.info("Document saved successfully to user: {}", savedEntity.getUserCredentialsEntity().getAccountId());

        return savedEntity.getDocumentsId() != null;
    }

    @Override
    public void verifyUserDocBeforePersisting(DocumentDTO documentDTO, DocumentEntity userDocs) {

        // Fetch the key
        String apiKey = Optional.ofNullable(getApiKey)
                .orElseThrow(() -> new IllegalStateException("API_KEY not found in environment variable."));

        try {
            PremblyLivelinessResponse response = webClient.post()
                    .uri("/api/v1/verification/api/document_w_face/")
                    .header("X-Api-Key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of(
                            "doc_image", documentDTO.getDocumentImage(),
                            "doc_type", documentDTO.getDocumentType(),
                            "doc_country", "NG",
                            "selfie_image", userDocs.getUserCredentialsEntity().getLivelinessPhoto()
                    ))
                    .retrieve()
                    .bodyToMono(PremblyLivelinessResponse.class)
                    .block();

            if (response == null) {
                logger.error("Prembly returned null response");
                throw new IllegalStateException("Prembly returned null response");
            }

            logger.info("Prembly response: {}", response);

            if (Boolean.TRUE.equals(response.getStatus())) {
                logger.info("Document verified successfully: {}", response.getMessage());

            } else {
                logger.warn("Document verification failed: {}", response.getMessage());
                throw new IllegalStateException("Document verification failed: " + response.getMessage());
            }

        } catch (Exception e) {
            logger.error("Error during liveliness check: ", e);
            throw new RuntimeException(e);
        }
    }

    // Safe helper method to compare date strings without NullPointerExceptions
    private void validateExpiration(DocumentDTO incoming, DocumentEntity existing, String docName) {
        if (incoming != null && existing != null) {
            // If existing expiration is LATER than incoming expiration, reject

            switch (docName) {
                case "NATIONAL_ID" -> {
                    if (existing.getNationalDocNumber() != null) {
                        throw new IllegalStateException("User's " + docName + " document already exists on the system.");
                    }
                }
                case "VOTERS_CARD" -> {
                    if (existing.getVotersDocNumber() != null) {
                        throw new IllegalStateException("User's " + docName + " document already exists on the system.");
                    }
                }
                case "DRIVERS_LICENSE" -> {
                    if (existing.getDriversDocNumber() != null) {
                        if (incoming.getDocumentNumber().equals(existing.getDriversDocNumber()) || incoming.getDocumentExpiration().compareTo(existing.getDriversDocExpiry()) <= 0) {
                            throw new IllegalStateException("The same or newer " + docName + " document already exists on the system.");
                        }
                    }
                }
                case "PASSPORT" -> {
                    if (existing.getPassportDocNumber() != null) {
                        if (incoming.getDocumentNumber().equals(existing.getPassportDocNumber()) || incoming.getDocumentExpiration().compareTo(existing.getPassportDocExpiry()) <= 0) {
                            throw new IllegalStateException("The same or newer " + docName + " document already exists on the system.");
                        }
                    }
                }
                default -> throw new IllegalArgumentException("Unsupported document type: " + docName);
            }


        }
    }

    //Get user details to display in profile section
    @Override
    public UserCredentialsEntity getUserCredentials(String user_id) {

        Long userId = Long.parseLong(user_id);

        return userCredRepo.findById(userId).orElseThrow(() -> new EntityNotFoundException("User credentials not found: " + userId));
    }

    @Override
    public Integer updateConfidenceScore(Long userId) {

        logger.info("updating confidence score: {}", userId);

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByAccountId(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        DocumentEntity userDocs = documentRepo.findUserByAccountId(verifiedUser.getUserCredentialsEntity().getAccountId());

        //60 means NIN Card image has been manually checked against liveliness photo

        if (Boolean.TRUE.equals(verifiedUser.getManuallyVerified())) {

            if (userDocs.getNationalDocImage() != null && userDocs.getVotersDocImage() != null && userDocs.getDriversDocImage() != null && userDocs.getPassportDocImage() != null) {
                verifiedUser.setConfidenceScore(80);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getDriversDocImage() != null && userDocs.getPassportDocImage() != null) {
                verifiedUser.setConfidenceScore(77);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getVotersDocImage() != null && userDocs.getPassportDocImage() != null) {
                verifiedUser.setConfidenceScore(75);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getVotersDocImage() != null && userDocs.getDriversDocImage() != null) {
                verifiedUser.setConfidenceScore(72);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getPassportDocImage() != null) {
                verifiedUser.setConfidenceScore(70);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getDriversDocImage() != null) {
                verifiedUser.setConfidenceScore(66);
            } else if (userDocs.getNationalDocImage() != null && userDocs.getVotersDocImage() != null) {
                verifiedUser.setConfidenceScore(63);
            } else if (userDocs.getNationalDocImage() != null) {
                verifiedUser.setConfidenceScore(60);
            }

            //Add address verified
            if (verifiedUser.getAddressVerified() == true) {
                verifiedUser.setConfidenceScore(verifiedUser.getConfidenceScore() + 10);
            }

            //if the passport /license is expired , downgrade the score
        }

        VerificationRequestEntity newUser = verificationRepo.save(verifiedUser);

        return newUser.getConfidenceScore();

    }

    @Override
    public Map<String, String> getUserDocuments(String user) {
        Long userId = Long.parseLong(user);
        DocumentEntity userDocs = documentRepo.findUserByAccountId(userId);

        Map<String, String> documents = new HashMap<>();

        if (userDocs == null) {
            // Return empty/null values instead of crashing when a user has no documents yet
            documents.put("national_id", null);
            documents.put("voters_card", null);
            documents.put("drivers_license", null);
            documents.put("passport", null);
            return documents;
        }

        // HashMap safely allows null values if only some documents have been uploaded
        documents.put("national_id", userDocs.getNationalDocImage());
        documents.put("voters_card", userDocs.getVotersDocImage());
        documents.put("drivers_license", userDocs.getDriversDocImage());
        documents.put("passport", userDocs.getPassportDocImage());

        return documents;
    }

}
