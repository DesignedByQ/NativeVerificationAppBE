package com.nativeverificationappbe.api.controllers;

import com.nativeverificationappbe.api.models.*;
import com.nativeverificationappbe.api.repos.VendorRepo;
import com.nativeverificationappbe.api.repos.VerificationRepo;
import com.nativeverificationappbe.api.services.OperationalServicesImp;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/nativeverificationappbe/api/vendor")
@RequiredArgsConstructor
public class VendorController {

    private final static Logger logger = LoggerFactory.getLogger(VendorController.class);

    private final VendorRepo vendorRepo;

    private final OperationalServicesImp operationalServices;

    private final VerificationRepo verificationRepo;

    //Vendor sends request for user to verify via app, if successful the response is the users details the vendor requested
    @PostMapping(path = "/requestuserdetails", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, Object>> requestUserDetails(@Valid @RequestBody VerificationRequestedDetailsDTO verificationRequestedDetailsDTO, HttpServletRequest request) {

        //Check if vendor is validated
        VendorEntity vendorEntity = vendorRepo.findById(verificationRequestedDetailsDTO.getVendorId()).orElseThrow(() -> new EntityNotFoundException("Vendor not found: {}" + verificationRequestedDetailsDTO.getVendorName()));

        if (!vendorEntity.getVerified()) {
            return ResponseEntity.notFound().build();
        }

        // 1. Extract the requestId from SLF4J MDC (with a fallback if MDC wasn't populated)

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByAccountId(verificationRequestedDetailsDTO.getUserAccountId()).orElseThrow(() -> new EntityNotFoundException("User not found: {}" + verificationRequestedDetailsDTO.getUserAccountId()));

        String mdcRequestId = MDC.get("requestId"); // Change "requestId" to match the exact key in your MDC filter
        if (mdcRequestId == null || mdcRequestId.isBlank()) {
            mdcRequestId = UUID.randomUUID().toString().substring(0, 8);
        }

        verifiedUser.setExpoReqId(mdcRequestId);
        verifiedUser.setStatus(RequestStatus.PENDING);

        verificationRepo.save(verifiedUser);

        //Find the user then send a notification for approval
        //func needs to send notification via expo and expo TOKENid
        Map<String, Object> notificationSent = operationalServices.sendVerificationPrompt(verificationRequestedDetailsDTO, verifiedUser);

        //Confirm to the vendor that notification was sent to user or not.
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(notificationSent);
    }

    //User pressing notification triggers this endpoint to update status
    @PostMapping(path = "/respond", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, Object>> updateVendorVerificationStatus(@Valid @RequestBody VendorVerificationStatusDTO vendorVerificationStatus, HttpServletRequest request) {

        logger.info("Response from notification: {}", vendorVerificationStatus);
        //Add time limit for user to approve

//        HttpSession session = request.getSession(false);
//
//        if (session == null || session.getAttribute("USER_ID") == null) {
//            return ResponseEntity.ok(Map.of(
//                    "sessionStillLive", false,
//                    "message", "Session expired. Please log in again."
//            ));
//        }
//
//        String user = session.getAttribute("USER_ID").toString();

        Boolean approved = operationalServices.updateRequestStatus(vendorVerificationStatus);

        String message = approved
                ? "Your verified details have been shared with the vendor."
                : "The verification request has been rejected.";

        return ResponseEntity.ok(Map.of(
                "sessionStillLive", true,
                "status", approved ? "APPROVED" : "REJECTED",
                "requestId", vendorVerificationStatus.getRequestId(),
                "approved", approved,
                "message", message
        ));

    }

    //Vendor continuously polls this endpoint to find out if it is approved or rejected then receives the details if approved
    @GetMapping(value = "/status/{requestId}", produces = "application/json")
    public ResponseEntity<Map<String, Object>> getRequestStatus(@PathVariable("requestId") String requestId, VerificationRequestedDetailsDTO verificationRequestedDetailsDTO, HttpServletRequest request) {

        //Check if vendor is validated
        VendorEntity vendorEntity = vendorRepo.findById(verificationRequestedDetailsDTO.getVendorId()).orElseThrow(() -> new EntityNotFoundException("Vendor not found: {}" + verificationRequestedDetailsDTO.getVendorName()));

        if (!vendorEntity.getVerified()) {
            return ResponseEntity.notFound().build();
        }

//        HttpSession session = request.getSession(false);
//
//        if (session == null || session.getAttribute("USER_ID") == null) {
//            return ResponseEntity.notFound().build();
//        }
//
//        String user = session.getAttribute("USER_ID").toString();

        //Go and find out is the req approved?
        Map<String, Object> approved = operationalServices.didUserApproveNotification(requestId, verificationRequestedDetailsDTO);

        //If yes then return the user details dto
        if (approved.get("status") != RequestStatus.APPROVED){
            return ResponseEntity.status(HttpStatus.TOO_EARLY).body(approved);
        } else {
            return ResponseEntity.status(HttpStatus.OK).body(approved);
        }

    }


    //Function to save expo token after user confirms account
    @PostMapping(path = "/saveexpotoken", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Boolean> persistExpoToken(@RequestBody ExpoTokenDTO expoTokenDTO, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if (session == null || session.getAttribute("USER_ID") == null) {
            return ResponseEntity.ok(Boolean.FALSE);
        }

        String user = session.getAttribute("USER_ID").toString();

        Boolean tokenPersisted = operationalServices.saveExpoToken(expoTokenDTO, user);

        return ResponseEntity.ok(tokenPersisted);
    }

    @Transactional(readOnly = true)
    @GetMapping(path = "/requestdetails", produces = "application/json")
    public ResponseEntity<?> getVerificationRequestDetails(@RequestParam String requestId) {

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByRequestId(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Request not found: {}" + requestId));

        VerificationRequestedDetailsEntity verificationRequestedDetails = vendorRepo.findRequestByUserId(verifiedUser.getUserCredentialsEntity().getAccountId())
                .orElseThrow(() -> new EntityNotFoundException("VerificationRequestedDetailsEntity not found."));

        //logger.info("USER ID: {}", verifiedUser.getUserCredentialsEntity().getAccountId().toString());
        return ResponseEntity.ok(Map.of(
                "requestId", requestId,
                "vendorName", verificationRequestedDetails.getVendor().getVendorName(),
                "requestedFields", verificationRequestedDetails.getVendorRequestList(),
                "status", verifiedUser.getStatus(),
                "userId", verifiedUser.getUserCredentialsEntity().getAccountId().toString()
        ));
    }

}