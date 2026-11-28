package vg.identity.model.application;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TelegramBotToConfirm(
        String botUsername,
        Integer userVersion
) {
    public TelegramBotToConfirm(String botUsername) {
        this(botUsername, null);
    }
}
