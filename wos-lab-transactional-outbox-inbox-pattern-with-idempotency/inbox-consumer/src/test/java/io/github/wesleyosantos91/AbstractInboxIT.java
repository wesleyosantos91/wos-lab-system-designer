package io.github.wesleyosantos91;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;

import java.util.Optional;

@Testcontainers
@Import(TestcontainersConfiguration.class)
public abstract class AbstractInboxIT {

    private static final Logger log = LoggerFactory.getLogger(AbstractInboxIT.class);
    protected static final String QUEUE_NAME = "payment-events";

    @Container
    static LocalStackContainer localstack = createLocalStackContainer();

    private static LocalStackContainer createLocalStackContainer() {
        Optional<String> authToken = DotEnv.get("LOCALSTACK_AUTH_TOKEN");
        if (authToken.isPresent()) {
            log.info("LOCALSTACK_AUTH_TOKEN encontrado no .env — subindo LocalStack Pro para o teste de integração");
            return new LocalStackContainer(DockerImageName.parse("localstack/localstack-pro:latest"))
                    .withEnv("LOCALSTACK_AUTH_TOKEN", authToken.get())
                    .withServices("sqs");
        }
        log.info("LOCALSTACK_AUTH_TOKEN não encontrado no .env — usando LocalStack community para o teste de integração");
        return new LocalStackContainer(DockerImageName.parse("localstack/localstack:latest")).withServices("sqs");
    }

    protected static SqsClient sqsClient;
    protected static String queueUrl;

    @DynamicPropertySource
    static void awsProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.aws.sqs.endpoint", () -> localstack.getEndpoint().toString());
        registry.add("spring.cloud.aws.region.static", localstack::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", localstack::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", localstack::getSecretKey);
    }

    @BeforeAll
    static void createQueue() {
        sqsClient = SqsClient.builder()
                .endpointOverride(localstack.getEndpoint())
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(localstack.getAccessKey(), localstack.getSecretKey())))
                .build();
        queueUrl = sqsClient.createQueue(CreateQueueRequest.builder().queueName(QUEUE_NAME).build()).queueUrl();
    }

    @AfterAll
    static void closeClient() {
        sqsClient.close();
    }
}
