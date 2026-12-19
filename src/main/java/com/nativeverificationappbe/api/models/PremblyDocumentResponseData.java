package com.nativeverificationappbe.api.models;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class PremblyDocumentResponseData {

    @JsonProperty("detail")
    private String detail;

    @JsonProperty("status")
    private Map<String, Object> status;

    @JsonProperty("response_code")
    private String responseCode;

    @JsonProperty("nin_data")
    private PremblyLivelinessResponseNinData ninData;

    @JsonProperty("face_data")
    private PremblyLivelinessResponseFaceData faceData;

}
