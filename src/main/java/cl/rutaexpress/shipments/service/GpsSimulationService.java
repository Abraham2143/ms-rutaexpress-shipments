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
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GpsSimulationService {
    private static final Logger LOG = LoggerFactory.getLogger(GpsSimulationService.class);

    private final ShipmentRepository repository;
    private final Optional<ShipmentGpsKafkaPublisher> gpsPublisher;
    private final ShipmentNotificationPublisher notificationPublisher;
    private final Map<Long, Integer> routeStepByShipment = new ConcurrentHashMap<>();

    public GpsSimulationService(ShipmentRepository repository,
                                Optional<ShipmentGpsKafkaPublisher> gpsPublisher,
                                ShipmentNotificationPublisher notificationPublisher) {
        this.repository = repository;
        this.gpsPublisher = gpsPublisher;
        this.notificationPublisher = notificationPublisher;
    }

    public void simulateRoute(Long shipmentId) {
        Shipment shipment = repository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Envío no encontrado: " + shipmentId));

        // 5 puntos de ruta (Valparaíso / Placilla -> Viña): 1 punto por cada clic en GPS
        double[][] waypoints = {
                {-33.1165, -71.5667}, // Punto 1 (20%): Salida bodega Placilla
                {-33.0950, -71.5780}, // Punto 2 (40%): En ruta
                {-33.0710, -71.5920}, // Punto 3 (60%): Tramo medio
                {-33.0520, -71.6050}, // Punto 4 (80%): Proximidad a destino (alerta RabbitMQ)
                {-33.0458, -71.6197}  // Punto 5 (100%): Llegada a destino
        };

        int step = routeStepByShipment.getOrDefault(shipmentId, 0);
        routeStepByShipment.put(shipmentId, (step + 1) % waypoints.length);

        int progressPercent = (int) Math.round(((step + 1) * 100.0) / waypoints.length);
        boolean nearDestination = (step == waypoints.length - 2);

        ShipmentGpsEventV1 gpsEvent = ShipmentGpsEventV1.of(
                shipment.getId(),
                shipment.getTrackingNumber(),
                shipment.getEstado().name(),
                waypoints[step][0],
                waypoints[step][1],
                48.5,
                progressPercent,
                nearDestination
        );

        gpsPublisher.ifPresent(pub -> pub.publish(gpsEvent));

        if (nearDestination) {
            ShipmentNotification alert = ShipmentNotification.from(
                    shipment,
                    "ALERTA GPS: Tu pedido " + shipment.getTrackingNumber() + " está a 2 minutos de llegar."
            );
            notificationPublisher.sendDirect(alert);
            LOG.info("tracking={} result=gps_proximity_notification_sent", shipment.getTrackingNumber());
        }
    }
}