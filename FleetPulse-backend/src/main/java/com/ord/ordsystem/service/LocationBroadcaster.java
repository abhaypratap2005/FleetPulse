package com.ord.ordsystem.service;

import com.ord.ordsystem.api.ApiModels.DeliveryResponse;
import com.ord.ordsystem.api.ApiModels.VehicleLocationSnapshot;
import com.ord.ordsystem.config.MetricsConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Broadcasts live vehicle telemetry and delivery status transitions to subscribed
 * STOMP WebSocket clients.
 */
@Service
public class LocationBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(LocationBroadcaster.class);
    public static final String TOPIC_VEHICLES = "/topic/vehicles";
    public static final String TOPIC_DELIVERIES = "/topic/deliveries";

    private final SimpMessagingTemplate messagingTemplate;
    private final MetricsConfig metrics;

    public LocationBroadcaster(SimpMessagingTemplate messagingTemplate, MetricsConfig metrics) {
        this.messagingTemplate = messagingTemplate;
        this.metrics = metrics;
    }

    public void broadcastLocation(VehicleLocationSnapshot snapshot) {
        try {
            messagingTemplate.convertAndSend(TOPIC_VEHICLES, snapshot);
            metrics.incrementWebsocketBroadcast();
        } catch (Exception ex) {
            log.warn("Failed to broadcast location for vehicle {}: {}", snapshot.vehicleId(), ex.getMessage());
        }
    }

    public void broadcastDeliveryUpdate(DeliveryResponse delivery) {
        try {
            messagingTemplate.convertAndSend(TOPIC_DELIVERIES, delivery);
            metrics.incrementWebsocketBroadcast();
        } catch (Exception ex) {
            log.warn("Failed to broadcast delivery update {}: {}", delivery.id(), ex.getMessage());
        }
    }
}
