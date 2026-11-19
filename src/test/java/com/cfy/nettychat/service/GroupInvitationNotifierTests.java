package com.cfy.nettychat.service;

import com.cfy.nettychat.dto.GroupInvitationView;
import com.cfy.nettychat.netty.NioWebSocketHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;

class GroupInvitationNotifierTests {
    @Test
    void notificationIsSentOnlyAfterCommit() {
        EmbeddedChannel channel = new EmbeddedChannel();
        NioWebSocketHolder.bind("alice", channel);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            new GroupInvitationNotifier(new ObjectMapper()).notifyAfterCommit(
                    "alice", "created", GroupInvitationView.builder().id(1L).build(), null);
            assertNull(channel.readOutbound());
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
            assertNotNull(channel.readOutbound());
        } finally {
            TransactionSynchronizationManager.clear();
            NioWebSocketHolder.remove(channel);
            channel.finishAndReleaseAll();
        }
    }
}
