package com.im.service.event;

import com.im.common.protocol.WSMessage;
import com.im.netty.event.UserOnlineEvent;
import com.im.service.service.IMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OfflineSyncListener {

    private final IMessageService messageService;

    @Async
    @EventListener
    public void handleUserOnline(UserOnlineEvent event) {
        Long userId = event.getUserId();
        List<String> offlineMessages = messageService.getOfflineMessages(userId);
        if (offlineMessages.isEmpty()) {
            return;
        }
        log.info("推送离线消息: userId={}, count={}", userId, offlineMessages.size());
        if (event.getChannel().isActive()) {
            WSMessage syncMsg = WSMessage.builder()
                    .type("SYNC")
                    .data(offlineMessages)
                    .timestamp(System.currentTimeMillis())
                    .build();
            event.getChannel().writeAndFlush(syncMsg);
        }
    }
}
