package kz.samat.smarthealth.medicalrecordservice.config;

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
 * How this service talks to the others about medical records:
 * <ul>
 *   <li>it sends each saved record on {@code medical-record.saved}, for sh-notification-service to ask the patient
 *   whether to analyze it;</li>
 *   <li>it sends the record on {@code medical-record.analysis-requested} once the patient agrees, for
 *   sh-medical-record-analyzer;</li>
 *   <li>it reads the analyzer's results on {@code medical-record.analyzed} from its own queue, and stores them.</li>
 * </ul>
 * Each service declares and owns the queues it reads. A result that still fails after the retries
 * (spring.rabbitmq.listener.simple.retry) moves to the dead-letter queue, to be looked at instead of being lost or
 * retried forever.
 */
@Configuration
public class RabbitMqConfig {

    /** The exchange for medical record events, shared with sh-medical-record-analyzer and sh-notification-service. */
    public static final String MEDICAL_RECORDS_EXCHANGE = "medical-records";

    public static final String MEDICAL_RECORD_SAVED_ROUTING_KEY = "medical-record.saved";

    public static final String MEDICAL_RECORD_ANALYSIS_REQUESTED_ROUTING_KEY = "medical-record.analysis-requested";

    public static final String MEDICAL_RECORD_ANALYZED_ROUTING_KEY = "medical-record.analyzed";

    public static final String MEDICAL_RECORD_ANALYZED_QUEUE = "medical-record-service.medical-record-analyzed";

    public static final String MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE = MEDICAL_RECORD_ANALYZED_QUEUE + ".dlq";

    /** Declared by every service that uses it, with the same settings, so they can start in any order. */
    @Bean
    public TopicExchange medicalRecordsExchange() {
        return new TopicExchange(MEDICAL_RECORDS_EXCHANGE, true, false);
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

    /**
     * Messages as JSON, which sh-medical-record-analyzer, written in Python, reads and writes. It sends no Java
     * type header, so the type of a message it sends comes from the listener method's parameter.
     */
    @Bean
    public MessageConverter jsonMessageConverter(JsonMapper jsonMapper) {
        return new JacksonJsonMessageConverter(jsonMapper);
    }
}
