package com.nativeverificationappbe.api.controllers;

import com.nativeverificationappbe.api.models.NINandSelfieDTO;
import com.nativeverificationappbe.api.models.OTPrequest;
import com.nativeverificationappbe.api.models.UserCredentialsDTO;
import com.nativeverificationappbe.api.models.UserCredentialsEntity;
import com.nativeverificationappbe.api.repos.UserCredRepo;
import com.nativeverificationappbe.api.services.SignUpServicesImp;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
//import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Map;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/nativeverificationappbe/api/newuser")
@RequiredArgsConstructor
public class SignUpController {

    private final SignUpServicesImp signUpServices;

    private final UserCredRepo userCredRepo;

    private static final Logger logger = LoggerFactory.getLogger(SignUpController.class);

    @PostMapping(value = "/signup", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, Object>> signup(@RequestBody NINandSelfieDTO ninAndSelfieDTO, HttpServletRequest request) {

        // 1. Create HTTP session
        HttpSession session = request.getSession(true);
        logger.info(session.getId());

        // 2. Dynamically set session attributes from DB record Update MDC dynamically
        String id = signUpServices.randomFiveDigit();

        session.setAttribute("ROLE", "ROLE_NEW_USER");
        session.setAttribute("USER_ID", "user_"+id);
        MDC.put("userId", "user_"+id);
        MDC.put("sessionId", session.getId());

        // Simple log statement - MDC automatically injects Req ID, Session ID, and User ID!
        logger.info("User signup process initiated.");

        var count = signUpServices.incrementAndGetCount(session.getId());

        logger.info("Number of attempts has been made by this user to sign up: {}", count);

        if (count > 3) {
            logger.error("User has tried to many times to verify.");

            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                            "status", false,
                            "message", "User has initiated too many verification attempts!",
                            "sessionId", session.getId()
                    )
            );
        }

        //logger.info(String.valueOf(ninAndSelfieDTO));

        Boolean selfieIsReal = signUpServices.livelinessCheck(ninAndSelfieDTO);

        if (!selfieIsReal) {
            logger.error("Liveliness check returned false.");
            //create global exception class
            //throw new VerificationFailedException("Selfie submitted failed realness check.");

        }

        //If liveliness check is successful it goes to the nin with face endpoint check
        UserCredentialsDTO ninMatch = signUpServices.ninAndFaceCheck(ninAndSelfieDTO);

        if (ninMatch == null) {

            logger.error("NIN and Selfie check returned null.");
            //throw new VerificationFailedException("NIN and Selfie submitted has failed to find a match.");

        } else {

            //User confirms details at FE
            return ResponseEntity.status(HttpStatus.OK).body(Map.of(
                            "status", true,
                            "ninResponse", ninMatch,
                            "message", "NIN and Selfie verified successfully.",
                            "sessionId", session.getId()
                        )
                    );

        }

        // tests
        return null;

    }

    @PostMapping(value = "/createaccount", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, String>> createaccount(@RequestBody UserCredentialsDTO userCredentialsDTO, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        Long accountCreated = signUpServices.createAccount(userCredentialsDTO, session);

        if (accountCreated != null) {

            return ResponseEntity.status(HttpStatus.OK).body(
                    Map.of(
                            "status", HttpStatus.CREATED.toString(),
                            "message", "New account created successfully.",
                            "sessionId", session.getId(),
                            "sessionUser", accountCreated.toString(),
                            "accountCreated", "true"
                    )
            );

        }

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                Map.of(
                        "message", "User account was not created, failed to persist credentials, check you don't have an existing account or contact support for assistance.",
                        "status", HttpStatus.EXPECTATION_FAILED.toString(),
                        "accountCreated", "false"
                        )
        );

    }

    //gets the phone from user id then sends to persist otp
    @GetMapping(value = "/otp", produces = "application/json")
    public ResponseEntity<Map<String, String>> triggerOTP(HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        String user_id = session.getAttribute("USER_ID").toString();

        Long userId = Long.parseLong(user_id);

        //Get phone number
        UserCredentialsEntity user = userCredRepo.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with ID: " + userId));

        String number = user.getPhone();
        logger.info(number);
        if (number == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(
                    Map.of(
                        "status", HttpStatus.BAD_REQUEST.toString(),
                        "message", "User does not exist or has no phone number."
                    )
                );
        }

        if (signUpServices.persistOTP(number)) {
            return ResponseEntity.status(HttpStatus.OK)
                .body(
                    Map.of(
                        "status", HttpStatus.OK.toString(),
                        "message", "New OTP persisted successfully.",
                        "signUpId", user_id,
                        "sessionId", session.getId()
                        )
                );
        } else {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                Map.of(
                    "status", HttpStatus.BAD_REQUEST.toString(),
                    "message", "Error trying to add new OTP to entity."
                )
            );
        }

    }

    @PostMapping(value = "/phoneotp", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Boolean> receivePhoneOTPfromUser(@RequestBody OTPrequest otp, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        String userId = session.getAttribute("USER_ID").toString();

        logger.info("[/phoneotp] Confirming OTP matches for: {}", userId);

        return ResponseEntity.ok(signUpServices.checkPhoneOTPmatches(otp.getOtp(), userId));

    }

    @PostMapping(value = "/emailotp", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, String>> receiveEmailOTPfromUser(@RequestBody OTPrequest otp, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        String userId = session.getAttribute("USER_ID").toString();

        logger.info("[/emailotp] Confirming OTP matches for: {}", userId);

        Boolean otpVerified = signUpServices.checkEmailOTPmatches(otp.getOtp(), userId);

        return ResponseEntity.ok(Map.of(
                "sessionId", session.getId(),
                "sessionUser", userId,
                "otpVerified", otpVerified.toString()));
    }

    @PostMapping(value = "/updateemailotp", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, String>> receiveEmailOTPfromUserToUpdate(@RequestBody OTPrequest otp, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        String userId = session.getAttribute("USER_ID").toString();

        logger.info("[/updateemailotp] Confirming OTP matches for: {}", userId);

        Boolean otpVerified = signUpServices.checkEmailOTPmatches(otp.getOtp(), userId);
        //create another endpoint to check the otp match but also update the email to new one from usercredentialupate variable
        logger.info("otpVerified: {}", otpVerified);
        Boolean emailUpdated = null;

        if (otpVerified) {
            //get user and update email and nullify other
            emailUpdated = signUpServices.updateEmail(userId);
        }
        logger.info("emailUpdated: {}", emailUpdated);
        return ResponseEntity.ok(Map.of(
                "sessionId", session.getId(),
                "sessionUser", userId,
                "otpVerified", otpVerified.toString(),
                "emailUpdated", String.valueOf(emailUpdated)));
    }

    @PostMapping(value = "/updatephoneotp", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, String>> receivePhoneOTPfromUserToUpdate(@RequestBody OTPrequest otp, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        String userId = session.getAttribute("USER_ID").toString();

        logger.info("[/updatephoneotp] Confirming OTP matches for: {}", userId);

        Boolean otpVerified = signUpServices.checkPhoneOTPmatches(otp.getOtp(), userId);
        //create another endpoint to check the otp match but also update the email to new one from usercredentialupate variable
        logger.info("otpVerified: {}", otpVerified);
        Boolean phoneUpdated = null;

        if (otpVerified) {
            //get user and update email and nullify other
            phoneUpdated = signUpServices.updatePhone(userId);
        }
        logger.info("phoneUpdated: {}", phoneUpdated);
        return ResponseEntity.ok(Map.of(
                "sessionId", session.getId(),
                "sessionUser", userId,
                "otpVerified", otpVerified.toString(),
                "phoneUpdated", String.valueOf(phoneUpdated)));
    }

    @PostMapping(value = "/updatepasswordotp", consumes = "application/json", produces = "application/json")
    public ResponseEntity<Map<String, String>> receivePasswordOTPfromUserToUpdate(@RequestBody OTPrequest otp, HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if  (session == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("sessionStillLive", "noActiveSession"));
        }

        String userId = session.getAttribute("USER_ID").toString();

        logger.info("[/updatepasswordotp] Confirming OTP matches for: {}", userId);

        Boolean otpVerified = signUpServices.checkPasswordOTPmatches(otp.getOtp(), userId);

        logger.info("otpVerified: {}", otpVerified);
        Boolean passwordUpdated = null;

        if (otpVerified) {
            //get user and update email and nullify other
            passwordUpdated = signUpServices.updatePassword(userId);
        }
        logger.info("passwordUpdated: {}", passwordUpdated);
        return ResponseEntity.ok(Map.of(
                "sessionId", session.getId(),
                "sessionUser", userId,
                "otpVerified", otpVerified.toString(),
                "passwordUpdated", String.valueOf(passwordUpdated)));
    }

}
