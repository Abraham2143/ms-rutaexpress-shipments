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
        int progressPercent,
        boolean nearDestination,
        String occurredAt,
        String timestamp
) {
    public static ShipmentGpsEventV1 of(Long shipmentId, String trackingNumber, String status,
                                        double lat, double lng, double speedKmh, boolean nearDestination) {
        return of(shipmentId, trackingNumber, status, lat, lng, speedKmh, nearDestination ? 80 : 50, nearDestination);
    }

    public static ShipmentGpsEventV1 of(Long shipmentId, String trackingNumber, String status,
                                        double lat, double lng, double speedKmh,
                                        int progressPercent, boolean nearDestination) {
        String now = Instant.now().toString();
        return new ShipmentGpsEventV1(
                "gps-" + UUID.randomUUID(),
                shipmentId,
                trackingNumber,
                status,
                lat,
                lng,
                speedKmh,
                progressPercent,
                nearDestination,
                now,
                now
        );
    }
}