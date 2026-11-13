package kz.samat.smarthealth.medicalrecordservice;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/** Starts PostgreSQL, RabbitMQ and RustFS, an S3-compatible store, in Docker and points the service at them. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

    private static final int S3_PORT = 9000;
    private static final String ACCESS_KEY = "test-access-key";
    private static final String SECRET_KEY = "test-secret-key";

    @Bean
    @ServiceConnection
    public PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    @Bean
    @ServiceConnection
    public RabbitMQContainer rabbitmq() {
        return new RabbitMQContainer("rabbitmq:4.1.4-management");
    }

    @Bean
    public GenericContainer<?> rustfs() {
        return new GenericContainer<>("rustfs/rustfs:1.0.4")
                .withEnv("RUSTFS_ACCESS_KEY", ACCESS_KEY)
                .withEnv("RUSTFS_SECRET_KEY", SECRET_KEY)
                .withExposedPorts(S3_PORT)
                .waitingFor(Wait.forHttp("/health"));
    }

    @Bean
    public DynamicPropertyRegistrar minioProperties(GenericContainer<?> rustfs) {
        return registry -> {
            registry.add("minio.url", () -> "http://" + rustfs.getHost() + ":" + rustfs.getMappedPort(S3_PORT));
            registry.add("minio.access-key", () -> ACCESS_KEY);
            registry.add("minio.secret-key", () -> SECRET_KEY);
        };
    }
}
