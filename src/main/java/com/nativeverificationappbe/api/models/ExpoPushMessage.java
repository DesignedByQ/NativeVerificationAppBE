package com.nativeverificationappbe.api.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExpoPushMessage {
    private String to; // This is your ExponentPushToken[...]
    private String sound;
    private String title;
    private String body;
    private Map<String, Object> data;  // Extra info like requestId
}
