package cl.rutaexpress.shipments.service;

import cl.rutaexpress.shipments.entity.Shipment;
import cl.rutaexpress.shipments.exception.ResourceNotFoundException;
import cl.rutaexpress.shipments.messaging.ShipmentGpsEventV1;
import cl.rutaexpress.shipments.messaging.ShipmentGpsKafkaPublisher;
import cl.rutaexpress.shipments.messaging.ShipmentNotification;
import cl.rutaexpress.shipments.messaging.ShipmentNotificationPublisher;
import cl.rutaexpress.shipments.repository.ShipmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class GpsSimulationService {
    private static final Logger LOG = LoggerFactory.getLogger(GpsSimulationService.class);

    private final ShipmentRepository repository;
    private final Optional<ShipmentGpsKafkaPublisher> gpsPublisher;
    private final ShipmentNotificationPublisher notificationPublisher;

    public GpsSimulationService(ShipmentRepository repository,
                                Optional<ShipmentGpsKafkaPublisher> gpsPublisher,
                                ShipmentNotificationPublisher notificationPublisher) {
        this.repository = repository;
        this.gpsPublisher = gpsPublisher;
        this.notificationPublisher = notificationPublisher;
    }

    @Async
    public void simulateRoute(Long shipmentId) {
        Shipment shipment = repository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Envío no encontrado: " + shipmentId));

        // Ruta simulada de 5 puntos (Valparaíso / Placilla -> Viña)
        double[][] waypoints = {
                {-33.1165, -71.5667}, // Punto 1: Salida bodega
                {-33.0950, -71.5780}, // Punto 2: En ruta
                {-33.0710, -71.5920}, // Punto 3: Tramo medio
                {-33.0520, -71.6050}, // Punto 4: Proximidad a destino (dispara RabbitMQ)
                {-33.0458, -71.6197}  // Punto 5: Llegada al destino
        };

        for (int i = 0; i < waypoints.length; i++) {
            boolean nearDestination = (i == waypoints.length - 2);

            ShipmentGpsEventV1 gpsEvent = ShipmentGpsEventV1.of(
                    shipment.getId(),
                    shipment.getTrackingNumber(),
                    shipment.getEstado().name(),
                    waypoints[i][0],
                    waypoints[i][1],
                    48.5,
                    nearDestination
            );

            gpsPublisher.ifPresent(pub -> pub.publish(gpsEvent));

            // Origen 2 de notificaciones: Alerta de proximidad GPS hacia cola RabbitMQ
            if (nearDestination) {
                ShipmentNotification alert = ShipmentNotification.from(
                        shipment,
                        "ALERTA GPS: Tu pedido " + shipment.getTrackingNumber() + " está a 2 minutos de llegar."
                );
                notificationPublisher.sendDirect(alert);
                LOG.info("tracking={} result=gps_proximity_notification_sent", shipment.getTrackingNumber());
            }

            try {
                Thread.sleep(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}