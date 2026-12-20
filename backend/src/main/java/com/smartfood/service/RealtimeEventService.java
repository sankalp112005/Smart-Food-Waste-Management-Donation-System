package com.smartfood.service;

import com.corundumstudio.socketio.SocketIOServer;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Broadcasts lightweight, role-scoped and user-scoped Socket.IO events after transaction commit.
 */
@Service
public class RealtimeEventService {

    private final ObjectProvider<SocketIOServer> socketServerProvider;

    public RealtimeEventService(ObjectProvider<SocketIOServer> socketServerProvider) {
        this.socketServerProvider = socketServerProvider;
    }

    public void notifyDonationChanged(String action, Long donationId, Long donorId, String status) {
        Map<String, Object> payload = basePayload(action, donationId, null, status);
        runAfterCommit(() -> {
            emitToRoom("role:NGO", "donations:changed", payload);
            emitToRoom("role:ADMIN", "donations:changed", payload);
            if (donorId != null) {
                emitToRoom("user:" + donorId, "donations:changed", payload);
            }
            emitStatsChanged(payload);
        });
    }

    public void notifyClaimChanged(
            String action,
            Long donationId,
            Long requestId,
            Long donorId,
            Long ngoUserId,
            String status) {
        Map<String, Object> payload = basePayload(action, donationId, requestId, status);
        runAfterCommit(() -> {
            if (donorId != null) {
                emitToRoom("user:" + donorId, "claims:changed", payload);
                emitToRoom("user:" + donorId, "donations:changed", payload);
            }
            if (ngoUserId != null) {
                emitToRoom("user:" + ngoUserId, "claims:changed", payload);
            }
            emitToRoom("role:NGO", "donations:changed", payload);
            emitToRoom("role:ADMIN", "claims:changed", payload);
            emitToRoom("role:ADMIN", "donations:changed", payload);
            emitStatsChanged(payload);
        });
    }

    public void notifyTrustChanged(Long donorId) {
        Map<String, Object> payload = basePayload("TRUST_UPDATED", null, null, null);
        runAfterCommit(() -> {
            if (donorId != null) {
                emitToRoom("user:" + donorId, "trust:changed", payload);
            }
            emitToRoom("role:ADMIN", "trust:changed", payload);
        });
    }

    public void notifyBiogasChanged(String action, Long donationId, Long donorId) {
        Map<String, Object> payload = basePayload(action, donationId, null, null);
        runAfterCommit(() -> {
            emitToRoom("role:NGO", "biogas:changed", payload);
            emitToRoom("role:NGO", "donations:changed", payload);
            emitToRoom("role:ADMIN", "biogas:changed", payload);
            emitToRoom("role:ADMIN", "donations:changed", payload);
            if (donorId != null) {
                emitToRoom("user:" + donorId, "biogas:changed", payload);
                emitToRoom("user:" + donorId, "donations:changed", payload);
            }
            emitStatsChanged(payload);
        });
    }

    public void notifyAdminChanged(String action, Long entityId) {
        Map<String, Object> payload = basePayload(action, entityId, null, null);
        runAfterCommit(() -> {
            emitToRoom("role:ADMIN", "admin:changed", payload);
            emitToRoom("role:NGO", "donations:changed", payload);
            emitToRoom("role:NGO", "claims:changed", payload);
            emitToRoom("role:DONOR", "donations:changed", payload);
            emitStatsChanged(payload);
        });
    }

    private void runAfterCommit(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private void emitStatsChanged(Map<String, Object> payload) {
        emitToRoom("role:ADMIN", "stats:changed", payload);
    }

    private void emitToRoom(String room, String event, Map<String, Object> payload) {
        SocketIOServer server = socketServerProvider.getIfAvailable();
        if (server == null) {
            return;
        }
        server.getRoomOperations(room).sendEvent(event, payload);
    }

    private static Map<String, Object> basePayload(
            String action,
            Long donationId,
            Long requestId,
            String status) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("action", action);
        if (donationId != null) {
            payload.put("donationId", donationId);
        }
        if (requestId != null) {
            payload.put("requestId", requestId);
        }
        if (status != null) {
            payload.put("status", status);
        }
        payload.put("timestamp", Instant.now().toString());
        return payload;
    }
}
