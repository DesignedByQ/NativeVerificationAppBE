package com.nativeverificationappbe.api.models;

import com.nativeverificationappbe.api.config.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "verification_request") //change to user user_verification
@Data
@AllArgsConstructor
@NoArgsConstructor
public class VerificationRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long verificationReqId;
    private Integer phoneOTP;
    private Boolean phoneVerified = false;
    private Integer emailOTP;
    private Boolean emailVerified = false;
    private Integer passwordOTP;
    private Boolean passwordVerified = false;
    private String requestedCredentialUpdate;
    private LocalDateTime otpCreatedAt = null;
    @Column(unique= true)
    private String expoToken;
    @OneToOne
    @JoinColumn(name="users", nullable=false)
    private UserCredentialsEntity userCredentialsEntity;
    private Boolean addressVerified = false;
    @Column(name = "gate_photo", columnDefinition = "TEXT")
    private String gatePhoto;
    @Column(name = "door_photo", columnDefinition = "TEXT")
    private String doorPhoto;
    @Column(name = "face_photo", columnDefinition = "TEXT")
    private String facePhoto;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Column(name = "signature", columnDefinition = "TEXT")
    private String signature;
    private Integer confidenceScore;
    private Boolean manuallyVerified = false;
    private String expoReqId;
    private RequestStatus status;

}
