package cl.rutaexpress.shipments.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publica cada creación y cambio de estado de un envío en el tópico de línea de tiempo
 * de auditoría (rutaexpress.audit.timeline.v1) después del commit en Oracle.
 */
@Component
@ConditionalOnProperty(name = "rutaexpress.kafka.enabled", havingValue = "true")
public class AuditTimelineKafkaPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(AuditTimelineKafkaPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public AuditTimelineKafkaPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            JsonMapper jsonMapper,
            @Value("${rutaexpress.kafka.audit-timeline-topic:rutaexpress.audit.timeline.v1}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(ShipmentNotification notification) {
        ShipmentEventV1 event = ShipmentEventV1.from(notification);
        String key = (event.trackingNumber() != null && !event.trackingNumber().isBlank())
                ? event.trackingNumber()
                : event.shipmentId();
        try {
            String payload = jsonMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, key, payload).whenComplete((result, exception) -> {
                if (exception == null) {
                    LOG.info("shipmentId={} trackingNumber={} status={} eventId={} topic={} partition={} offset={} result=audit_timeline_published",
                            event.shipmentId(), event.trackingNumber(), event.status(), event.eventId(), topic,
                            result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                } else {
                    logFailure(event, exception);
                }
            });
        } catch (RuntimeException exception) {
            logFailure(event, exception);
        }
    }

    private void logFailure(ShipmentEventV1 event, Throwable exception) {
        Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
        LOG.error("shipmentId={} status={} eventId={} topic={} result=audit_timeline_publish_failed error={}",
                event.shipmentId(), event.status(), event.eventId(), topic, cause.getClass().getSimpleName());
    }
}