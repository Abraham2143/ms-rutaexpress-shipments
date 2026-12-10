package cl.rutaexpress.shipments.messaging;

import java.time.Instant;
import java.util.UUID;

public record ShipmentGpsEventV1(
        String eventId,
        Long shipmentId,
        String trackingNumber,
        String status,
        double lat,
        double lng,
        double speedKmh,
        boolean nearDestination,
        String occurredAt
) {
    public static ShipmentGpsEventV1 of(Long shipmentId, String trackingNumber, String status,
                                        double lat, double lng, double speedKmh, boolean nearDestination) {
        return new ShipmentGpsEventV1(
                "gps-" + UUID.randomUUID(),
                shipmentId,
                trackingNumber,
                status,
                lat,
                lng,
                speedKmh,
                nearDestination,
                Instant.now().toString()
        );
    }
}