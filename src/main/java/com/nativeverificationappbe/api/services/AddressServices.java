package com.nativeverificationappbe.api.services;

import com.nativeverificationappbe.api.models.AddressDetails;
import com.nativeverificationappbe.api.models.CoordsDetails;
import com.nativeverificationappbe.api.models.UserSpecifiedLocationDTO;

import java.util.Map;

public interface AddressServices {

    Map<String, Object> getUserAddress(String userId);

    Boolean saveUserAddress(String user_id, AddressDetails addressDTO);

    void saveVerificationPhotos(CoordsDetails coordsDetails, Long user);

    Double calculateRangeInMeters(CoordsDetails coords, Double deviceLat, Double deviceLng, String user_id);

    Boolean saveUserSignature(String signature, String user_id);

    void saveUserMapLocation(UserSpecifiedLocationDTO userSpecifiedLocationDTO, String user_id);
}
