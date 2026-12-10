package cl.rutaexpress.shipments.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "rutaexpress.kafka.enabled", havingValue = "true")
public class ShipmentGpsKafkaPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(ShipmentGpsKafkaPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String gpsTopic;

    public ShipmentGpsKafkaPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                     JsonMapper jsonMapper,
                                     @Value("${rutaexpress.kafka.gps-topic}") String gpsTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.gpsTopic = gpsTopic;
    }

    public void publish(ShipmentGpsEventV1 event) {
        try {
            String payload = jsonMapper.writeValueAsString(event);
            kafkaTemplate.send(gpsTopic, event.trackingNumber(), payload).whenComplete((result, exception) -> {
                if (exception == null) {
                    LOG.info("tracking={} topic={} partition={} offset={} lat={} lng={} near={} result=gps_published",
                            event.trackingNumber(), gpsTopic,
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset(),
                            event.lat(), event.lng(), event.nearDestination());
                } else {
                    LOG.error("tracking={} topic={} result=gps_publish_failed error={}",
                            event.trackingNumber(), gpsTopic, exception.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException exception) {
            LOG.error("tracking={} topic={} result=gps_serialize_failed error={}",
                    event.trackingNumber(), gpsTopic, exception.getClass().getSimpleName());
        }
    }
}