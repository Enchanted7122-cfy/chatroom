package com.cfy.nettychat.service;

import com.cfy.nettychat.dto.GroupInvitationNotification;
import com.cfy.nettychat.dto.GroupInvitationView;
import com.cfy.nettychat.dto.GroupSummaryView;
import com.cfy.nettychat.netty.NioWebSocketHolder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Component
@RequiredArgsConstructor
public class GroupInvitationNotifier {
    private final ObjectMapper objectMapper;

    public void notifyAfterCommit(String username, String action, GroupInvitationView invitation, GroupSummaryView groupSummary) {
        Runnable delivery = () -> deliver(username, action, invitation, groupSummary);
        if (TransactionSynchronizationManager.isActualTransactionActive() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { delivery.run(); }
            });
        } else {
            delivery.run();
        }
    }

    private void deliver(String username, String action, GroupInvitationView invitation, GroupSummaryView groupSummary) {
        Channel channel = NioWebSocketHolder.getChannel(username);
        if (channel == null) return;
        GroupInvitationNotification notification = GroupInvitationNotification.builder()
                .action(action).invitation(invitation).group(groupSummary).build();
        try {
            channel.writeAndFlush(new TextWebSocketFrame(objectMapper.writeValueAsString(notification)));
        } catch (JsonProcessingException ex) {
            log.warn("Failed to push group invitation notification to {}: {}", username, ex.getMessage());
        }
    }
}
