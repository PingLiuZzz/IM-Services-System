package com.im.common.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WSMessage {

    private String type;
    private Object data;
    private Long timestamp;

    public static WSMessage chat(Object chatData) {
        return WSMessage.builder()
                .type("CHAT")
                .data(chatData)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage system(String content) {
        return WSMessage.builder()
                .type("SYSTEM")
                .data(content)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage heartbeat() {
        return WSMessage.builder()
                .type("HEARTBEAT")
                .data("PONG")
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage ack(String msgId, int status) {
        return WSMessage.builder()
                .type("ACK")
                .data(java.util.Map.of("msgId", msgId, "status", status))
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage typing(Object typingData) {
        return WSMessage.builder()
                .type("TYPING")
                .data(typingData)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage recall(Object recallData) {
        return WSMessage.builder()
                .type("RECALL")
                .data(recallData)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage messageEdit(Object editData) {
        return WSMessage.builder()
                .type("MESSAGE_EDIT")
                .data(editData)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    public static WSMessage messagePin(Object pinData) {
        return WSMessage.builder()
                .type("MESSAGE_PIN")
                .data(pinData)
                .timestamp(System.currentTimeMillis())
                .build();
    }
}