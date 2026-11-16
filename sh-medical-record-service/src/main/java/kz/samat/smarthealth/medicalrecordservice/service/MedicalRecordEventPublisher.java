package kz.samat.smarthealth.medicalrecordservice.service;

import kz.samat.smarthealth.medicalrecordservice.config.RabbitMqConfig;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisRequestedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordSavedMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends a medical record, whole, as the API returns it, to RabbitMQ once the change is committed, so no service
 * gets a record that a rollback then removed. The template retries with exponential backoff
 * (spring.rabbitmq.template.retry); if RabbitMQ is still unreachable, the change stays saved and the failure is
 * logged, as the user's request must not fail because of a message.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicalRecordEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;

    /** For sh-notification-service, which asks the patient whether to analyze the record. */
    @TransactionalEventListener
    public void publish(MedicalRecordSavedMessage message) {
        send(RabbitMqConfig.MEDICAL_RECORD_SAVED_ROUTING_KEY, message.medicalRecord(), "saved");
    }

    /** For sh-medical-record-analyzer, once the patient asked for the analysis. */
    @TransactionalEventListener
    public void publish(MedicalRecordAnalysisRequestedMessage message) {
        // Keep the record's existing flat JSON contract, adding the request's correlation and time zone.
        var payload = jsonMapper.valueToTree(message.medicalRecord());
        var object = (tools.jackson.databind.node.ObjectNode) payload;
        object.put("requestId", message.requestId().toString());
        object.put("requestedAt", message.requestedAt().toString());
        object.put("timeZone", message.timeZone());
        send(RabbitMqConfig.MEDICAL_RECORD_ANALYSIS_REQUESTED_ROUTING_KEY, message.medicalRecord(), object, "for analysis");
    }

    private void send(String routingKey, MedicalRecordResponse record, String what) {
        send(routingKey, record, record, what);
    }

    private void send(String routingKey, MedicalRecordResponse record, Object payload, String what) {
        try {
            rabbitTemplate.convertAndSend(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE, routingKey, payload);
            log.info("Sent medical record {} of appointment {} {}", record.getId(), record.getAppointmentId(), what);
        } catch (AmqpException ex) {
            log.error("Could not send medical record {} of appointment {} {}: {}", record.getId(),
                    record.getAppointmentId(), what, ex.toString());
        }
    }
}
