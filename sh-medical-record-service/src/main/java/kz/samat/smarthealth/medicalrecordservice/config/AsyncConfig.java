package kz.samat.smarthealth.medicalrecordservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Runs document analyses in the background (spring.task.execution), so the request that asks for one does not wait
 * for the AI.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /** Keeps the request's trace id on the work it starts in the background. */
    @Bean
    public ContextPropagatingTaskDecorator contextPropagatingTaskDecorator() {
        return new ContextPropagatingTaskDecorator();
    }
}
