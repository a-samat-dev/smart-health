package kz.samat.smarthealth.notificationservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * The queues this service reads: medical records that sh-medical-record-service saved, to ask the patient whether
 * to analyze them, the analyses that sh-medical-record-analyzer sends, and the recommendations that
 * sh-dummy-appointment-recommender writes onto appointments. A message that still fails after the
 * retries (spring.rabbitmq.listener.simple.retry) moves to the dead-letter queue,
 * where it waits to be looked at instead of being lost or retried forever.
 */
@Configuration
public class RabbitMqConfig {

    /** The exchange for medical record events, shared with sh-medical-record-service and sh-medical-record-analyzer. */
    public static final String MEDICAL_RECORDS_EXCHANGE = "medical-records";

    public static final String MEDICAL_RECORD_SAVED_ROUTING_KEY = "medical-record.saved";

    public static final String MEDICAL_RECORD_SAVED_QUEUE = "notification-service.medical-record-saved";

    public static final String MEDICAL_RECORD_SAVED_DEAD_LETTER_QUEUE = MEDICAL_RECORD_SAVED_QUEUE + ".dlq";

    public static final String MEDICAL_RECORD_ANALYZED_ROUTING_KEY = "medical-record.analyzed";

    public static final String MEDICAL_RECORD_ANALYZED_QUEUE = "notification-service.medical-record-analyzed";

    public static final String MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE = MEDICAL_RECORD_ANALYZED_QUEUE + ".dlq";

    /** The exchange for appointment events, shared with sh-dummy-appointment-recommender. */
    public static final String APPOINTMENTS_EXCHANGE = "appointments";

    public static final String APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY = "appointment.recommendation-saved";

    public static final String APPOINTMENT_RECOMMENDATION_SAVED_QUEUE = "notification-service.appointment-recommendation-saved";

    public static final String APPOINTMENT_RECOMMENDATION_SAVED_DEAD_LETTER_QUEUE =
            APPOINTMENT_RECOMMENDATION_SAVED_QUEUE + ".dlq";

    /** Declared by every service that uses it, with the same settings, so they can start in any order. */
    @Bean
    public TopicExchange medicalRecordsExchange() {
        return new TopicExchange(MEDICAL_RECORDS_EXCHANGE, true, false);
    }

    @Bean
    public Queue medicalRecordSavedQueue() {
        // Rejected messages go through the default exchange straight to the dead-letter queue.
        return QueueBuilder.durable(MEDICAL_RECORD_SAVED_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(MEDICAL_RECORD_SAVED_DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue medicalRecordSavedDeadLetterQueue() {
        return QueueBuilder.durable(MEDICAL_RECORD_SAVED_DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding medicalRecordSavedBinding(Queue medicalRecordSavedQueue, TopicExchange medicalRecordsExchange) {
        return BindingBuilder.bind(medicalRecordSavedQueue).to(medicalRecordsExchange)
                .with(MEDICAL_RECORD_SAVED_ROUTING_KEY);
    }

    @Bean
    public Queue medicalRecordAnalyzedQueue() {
        // Rejected messages go through the default exchange straight to the dead-letter queue.
        return QueueBuilder.durable(MEDICAL_RECORD_ANALYZED_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue medicalRecordAnalyzedDeadLetterQueue() {
        return QueueBuilder.durable(MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding medicalRecordAnalyzedBinding(Queue medicalRecordAnalyzedQueue, TopicExchange medicalRecordsExchange) {
        return BindingBuilder.bind(medicalRecordAnalyzedQueue).to(medicalRecordsExchange)
                .with(MEDICAL_RECORD_ANALYZED_ROUTING_KEY);
    }

    /** Declared by every service that uses it, with the same settings, so they can start in any order. */
    @Bean
    public TopicExchange appointmentsExchange() {
        return new TopicExchange(APPOINTMENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue appointmentRecommendationSavedQueue() {
        // Rejected messages go through the default exchange straight to the dead-letter queue.
        return QueueBuilder.durable(APPOINTMENT_RECOMMENDATION_SAVED_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(APPOINTMENT_RECOMMENDATION_SAVED_DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue appointmentRecommendationSavedDeadLetterQueue() {
        return QueueBuilder.durable(APPOINTMENT_RECOMMENDATION_SAVED_DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding appointmentRecommendationSavedBinding(Queue appointmentRecommendationSavedQueue,
                                                         TopicExchange appointmentsExchange) {
        return BindingBuilder.bind(appointmentRecommendationSavedQueue).to(appointmentsExchange)
                .with(APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY);
    }

    /**
     * Reads messages as JSON. sh-medical-record-analyzer, written in Python, sends no Java type header, so the
     * type comes from the listener method's parameter.
     */
    @Bean
    public MessageConverter jsonMessageConverter(JsonMapper jsonMapper) {
        return new JacksonJsonMessageConverter(jsonMapper);
    }
}
