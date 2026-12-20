package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.*;
import com.nativeverificationappbe.api.repos.AddressRepo;
import com.nativeverificationappbe.api.repos.UserCredRepo;
import com.nativeverificationappbe.api.repos.VerificationRepo;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AddressServicesImp implements  AddressServices {

    private static final Logger logger = LoggerFactory.getLogger(AddressServicesImp.class);

    private final AddressRepo addressRepo;

    private final Mapper mapper;

    private final UserCredRepo userCredRepo;

    private final VerificationRepo verificationRepo;

    @Override
    public Map<String, Object> getUserAddress(String user_id){

        Long userId = Long.parseLong(user_id);

        try {

            UserCredentialsEntity user = userCredRepo.findById(userId).orElseThrow(() -> new RuntimeException("User not found with id: " + userId));

            VerificationRequestEntity verification = verificationRepo.findUserByAccountId(user.getAccountId())
                    .orElseThrow(() -> new EntityNotFoundException("Verification record not found for accountId: " + user.getAccountId()));

            return Map.of(
                    "userAddress", user.getAddress(),
                    "verification", verification.getAddressVerified()
            );

        } catch (Exception e) {
            logger.error("Error retrieving user's address.");
            return Map.of(
                    "error", "Failed to fetch address",
                    "userAddress", "null",
                    "verification", "null"
            );
        }

    }

    // Function to save address
    @Override
    public Boolean saveUserAddress(String user_id, AddressDetails addressDTO) {

        Long userId = Long.parseLong(user_id);

        // 1. Find user
        UserCredentialsEntity user = userCredRepo.findById(userId).orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));

        // 2. Save the new Address entity FIRST (turns it from transient to persistent)
        AddressEntity newAddress = addressRepo.save(mapper.addressDTOtoEntity(addressDTO));

        //Add address and save user
        user.setAddress(newAddress);
        userCredRepo.save(user);

        // 3. New address needs to be verified and manually validated by admin
        VerificationRequestEntity userVerified = verificationRepo.findUserByAccountId(user.getAccountId()).orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));

        userVerified.setAddressVerified(false);

        verificationRepo.save(userVerified);

        return true;
    }

    @Override
    public void saveVerificationPhotos(CoordsDetails coordsDetails, Long user) {

        VerificationRequestEntity verifiedUser = verificationRepo.findUserByAccountId(user).orElseThrow(() -> new EntityNotFoundException("User not found with id: " + user));

        try {

            if (coordsDetails.getGatePhoto() != null) {
                verifiedUser.setGatePhoto(coordsDetails.getGatePhoto());

            } else if (verifiedUser.getDoorPhoto() != null) {
                verifiedUser.setDoorPhoto(coordsDetails.getDoorPhoto());

            } else {
                verifiedUser.setFacePhoto(coordsDetails.getFacePhoto());

            }

            //Address verified needs to be set manually after checking photos
            //As it stands user can upload a pic of anything
            //Below is the automated version once AI is used to confirm at the frontend
//            if (verifiedUser.getGatePhoto() != null &&
//                    verifiedUser.getDoorPhoto() != null &&
//                    verifiedUser.getFacePhoto() != null &&
//                    verifiedUser.getSignature() != null) {
//                verifiedUser.setAddressVerified(true);
//            }

            verificationRepo.save(verifiedUser);

            //if all photos have been stored then send a flag to admin to check and mark as addressverified

        } catch (Exception e) {
            logger.error("Error persisting user's address photo.");
            throw new RuntimeException("Error persisting user's address photo.");
        }

    }

    @Override
    public Double calculateRangeInMeters(CoordsDetails coords, Double deviceLat, Double deviceLng, String user_id) {

        Long userId = Long.parseLong(user_id);

        UserCredentialsEntity user = userCredRepo.findById(userId).orElseThrow(() -> new EntityNotFoundException("User not found: " + user_id));

        Double addressLat = user.getAddress().getLatitude();
        Double addressLng = user.getAddress().getLongitude();

        logger.info("addressLat: {}", addressLat);
        logger.info("addressLng: {}", addressLng);
        logger.info("deviceLat: {}", deviceLat);
        logger.info("deviceLng: {}", deviceLng);

        if (addressLat == null || addressLng == null || deviceLat == null || deviceLng == null) {
            return null;
        }

        final double earthRadiusMeters = 6_371_000.0;

        double dLat = Math.toRadians(deviceLat - addressLat);
        double dLng = Math.toRadians(deviceLng - addressLng);

        double a =
                Math.pow(Math.sin(dLat / 2), 2)
                        + Math.cos(Math.toRadians(addressLat))
                        * Math.cos(Math.toRadians(deviceLat))
                        * Math.pow(Math.sin(dLng / 2), 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        double distanceMeters = earthRadiusMeters * c;

        logger.info("{} is {} meters within their saved address.", userId, distanceMeters);

        if (distanceMeters <= 50) {
            saveVerificationPhotos(coords, userId);
        }

        return distanceMeters;
    }

    @Override
    @Transactional // Ensures automatic dirty-checking and database synchronization
    public Boolean saveUserSignature(String signature, String userIdStr) {
        Long userId = Long.parseLong(userIdStr);

        VerificationRequestEntity user = verificationRepo.findUserByAccountId(userId)
                .orElseThrow(() -> new EntityNotFoundException("Verification record not found for accountId: " + userIdStr));

        user.setSignature(signature);
        verificationRepo.save(user); // Optional if @Transactional is present, but good for explicit intent

        return true; // If it reaches here without exception, the save/update succeeded
    }

    @Override
    public void saveUserMapLocation(UserSpecifiedLocationDTO userSpecifiedLocationDTO, String user_id) {

        Long userId = Long.parseLong(user_id);

        UserCredentialsEntity user = userCredRepo.findById(userId).orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));

        try {
            user.setUserSpecifiedLocationMapImage(userSpecifiedLocationDTO.getGateMapImage());
            user.setUserSpecifiedLocationLongitude(userSpecifiedLocationDTO.getGatePinCoords().getLng());
            user.setUserSpecifiedLocationLatitude(userSpecifiedLocationDTO.getGatePinCoords().getLat());

            userCredRepo.save(user);

            logger.info("Updated users gate location: {}", user.getAccountId());

        } catch (Exception e) {
            throw new RuntimeException("Error updating users gate location.");
        }

    }

}





