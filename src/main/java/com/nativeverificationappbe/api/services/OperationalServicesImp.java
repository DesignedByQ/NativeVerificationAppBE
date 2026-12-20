package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.*;
import com.nativeverificationappbe.api.repos.*;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class OperationalServicesImp implements OperationalServices{

    private static final Logger logger =  LoggerFactory.getLogger(OperationalServicesImp.class);

    private final DocumentRepo documentRepo;

    private final UserCredRepo userCredRepo;

    private final VerificationRepo verificationRepo;

    private final VendorRepo vendorRepo;

    private final RequestsRepo requestsRepo;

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
            PremblyDocumentResponse response = webClient.post()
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
                    .bodyToMono(PremblyDocumentResponse.class)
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

    @Transactional
    public void recordVerificationRequest(VerificationRequestedDetailsDTO dto) {

        VendorEntity vendor = vendorRepo.findById(dto.getVendorId())
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found: " + dto.getVendorId()));

        VerificationRequestedDetailsEntity request = new VerificationRequestedDetailsEntity();
        request.setInternalRequestId(dto.getInternalRequestId() != null
                ? dto.getInternalRequestId()
                : UUID.randomUUID().toString());
        request.setUserAccountId(dto.getUserAccountId());
        request.setVendorTransactionId(dto.getVendorTransactionId());
        request.setVendorRequestList(new ArrayList<>(dto.getVendorRequestList()));
        request.setCreatedAt(LocalDateTime.now());
        request.setVendor(vendor);

        requestsRepo.save(request);

        logger.info("Recording request entity: {}", request);
    }

    @Override
    public Map<String, Object> sendVerificationPrompt(VerificationRequestedDetailsDTO vendorReq, VerificationRequestEntity verifiedUser) {

        recordVerificationRequest(vendorReq);

        logger.info("Processing request ID: {}", verifiedUser.getVerificationReqId());

        RestTemplate restTemplate = new RestTemplate();
        String url = "https://exp.host/--/api/v2/push/send";

        // 1. Prepare the payload
        ExpoPushMessage payload = new ExpoPushMessage(
                verifiedUser.getExpoToken(),
                "default",
                "Verification Required",
                "A vendor is requesting your identity. Tap to verify.",
                Map.of(
                        "requestId", verifiedUser.getExpoReqId(),
                        "vendorName", vendorReq.getVendorName(),
                        "type", "VERIFICATION_REQUEST"
                )
        );

        // 2. Set headers
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));

        HttpEntity<ExpoPushMessage> entity = new HttpEntity<>(payload, headers);

        // 3. Send the request
        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            logger.info("Expo Push API raw response: {}", response.getBody());

            if (response.getStatusCode().is2xxSuccessful()) {
                logger.info("Push notification sent successfully!");
                return Map.of("message", "Push notification sent successfully!", "tokenSentToUser", true, "status", verifiedUser.getStatus());
            } else {
                return Map.of("message", "Expo returned status: " + response.getStatusCode(), "tokenSentToUser", false, "status", RequestStatus.FAILED);
            }
        } catch (Exception e) {
            logger.error("Error sending push notification: {}", e.getMessage(), e);
            return Map.of("message", "Error sending push notification: {}" + e.getMessage(), "tokenSentToUser", false, "requestIdSentToUser", false);
        }

    }

    @Override
    public Boolean updateRequestStatus(VendorVerificationStatusDTO vendorVerificationStatus) {

        Long userId = Long.parseLong(vendorVerificationStatus.getUserId());

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByAccountId(userId).orElseThrow(() -> new EntityNotFoundException("User not found"));

        if (verifiedUser.getExpoReqId().equals(vendorVerificationStatus.getRequestId()) && vendorVerificationStatus.getStatus() == true && verifiedUser.getStatus() == RequestStatus.PENDING) {
            verifiedUser.setStatus(RequestStatus.APPROVED);
            verificationRepo.save(verifiedUser);
            return true;
        }  else if (verifiedUser.getExpoReqId().equals(vendorVerificationStatus.getRequestId()) && verifiedUser.getStatus() == RequestStatus.PENDING) {
            verifiedUser.setStatus(RequestStatus.REJECTED);
            verificationRepo.save(verifiedUser);
            return false;
        } else {
            verifiedUser.setStatus(RequestStatus.FAILED);
            verificationRepo.save(verifiedUser);
            return false;
        }

    }

    @Override
    public Map<String, Object> didUserApproveNotification(String requestId, VerificationRequestedDetailsDTO verificationRequestedDetailsDTO){

        //If status is approved
        VerificationRequestEntity verifiedUser = verificationRepo.findUserByRequestId(requestId).orElseThrow(() -> new EntityNotFoundException("User not found"));

        // 1. Handle non-approved statuses cleanly
        if (verifiedUser.getStatus() != RequestStatus.APPROVED) {
            return Map.of(
                    "approved", false,
                    "status", verifiedUser.getStatus(),
                    "message", "Request has not been approved by the user."
            );
        }

        // 2. Build UserDetailsDTO with only the requested fields
        UserDetailsDTO userDetails = new UserDetailsDTO();
        var userCreds = verifiedUser.getUserCredentialsEntity();

        if (userCreds != null && verificationRequestedDetailsDTO.getVendorRequestList() != null) {
            for (RequestList item : verificationRequestedDetailsDTO.getVendorRequestList()) {
                switch (item) {
                    case CONFIDENCE_SCORE -> userDetails.setConfidenceScore(verifiedUser.getConfidenceScore());
                    case NIN -> userDetails.setNin(userCreds.getNin());
                    //case NIN_CONFIRMED -> userDetails.setNinConfirmed(userCreds.getNinConfirmed());
                    case PHONE -> userDetails.setPhone(userCreds.getPhone());
                    //case PHONE_CONFIRMED -> userDetails.setPhoneConfirmed(userCreds.getPhoneConfirmed());
                    case EMAIL -> userDetails.setEmail(userCreds.getEmail());
                    //case EMAIL_CONFIRMED -> userDetails.setEmailConfirmed(userCreds.getEmailConfirmed());
                    case FIRSTNAME -> userDetails.setFirstName(userCreds.getFirstname());
                    //case FIRSTNAME_CONFIRMED -> userDetails.setFirstNameConfirmed(userCreds.getFirstnameConfirmed());
                    case MIDDLENAME -> userDetails.setMiddleName(userCreds.getMiddlename());
                    //case MIDDLENAME_CONFIRMED -> userDetails.setMiddleNameConfirmed(userCreds.getMiddlenameConfirmed());
                    case LASTNAME -> userDetails.setLastName(userCreds.getSurname());
                    //case LASTNAME_CONFIRMED -> userDetails.setLastNameConfirmed(userCreds.getSurnameConfirmed());
                    case DOB -> userDetails.setDob(userCreds.getBirthdate());
                    //case DOB_CONFIRMED -> userDetails.setDobConfirmed(userCreds.getBirthdateConfirmed());
                    case GENDER -> userDetails.setGender(userCreds.getGender());
                    //case GENDER_CONFIRMED -> userDetails.setGenderConfirmed(userCreds.getGenderConfirmed());
                    case ACCOUNTID -> userDetails.setAccountId(userCreds.getAccountId());
                    //case ACCOUNTID_CONFIRMED -> userDetails.setAccountIdConfirmed(userCreds.getAccountIdConfirmed());
                }
            }
        }

        return Map.of(
                "approved", true,
                "status", verifiedUser.getStatus(),
                "requestId", requestId,
                "userDetails", userDetails
        );

    }

    @Override
    public Boolean saveExpoToken(ExpoTokenDTO expoTokenDTO, String user_id) {

        Long userId = Long.parseLong(user_id);

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByAccountId(userId).orElseThrow(() -> new EntityNotFoundException("User not found"));

        if (expoTokenDTO.getUserAccountId().equals(user_id)) {
            verifiedUser.setExpoToken(expoTokenDTO.getToken());
        }

        verificationRepo.save(verifiedUser);

        return true;

    }

}
