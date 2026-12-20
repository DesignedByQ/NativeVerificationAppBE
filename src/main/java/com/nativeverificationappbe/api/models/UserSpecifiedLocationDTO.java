package com.nativeverificationappbe.api.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserSpecifiedLocationDTO {

    private CoordinatesDTO deviceCoords;
    private CoordinatesDTO gatePinCoords;
    private String gateMapImage;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class CoordinatesDTO {
        private Double lat;
        private Double lng;
    }

}
