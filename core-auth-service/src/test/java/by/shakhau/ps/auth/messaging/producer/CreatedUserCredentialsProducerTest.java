package by.shakhau.ps.auth.messaging.producer;

import by.shakhau.ps.core.messaging.event.UserCredentialsCreatedEvent;
import by.shakhau.ps.core.service.exception.KafkaConnectionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatedUserCredentialsProducerTest {

    private static final String TOPIC = "user.credentials.created";

    @Mock
    private KafkaTemplate<String, UserCredentialsCreatedEvent> kafkaTemplate;

    @InjectMocks
    private CreatedUserCredentialsProducer producer;

    @Test
    @DisplayName("Отправка события создания учётных данных: публикует событие с ключом userId")
    void send_whenEventProvided_shouldSendEventWithUserIdKey() {
        // given
        UUID userId = UUID.randomUUID();
        UserCredentialsCreatedEvent event = new UserCredentialsCreatedEvent(userId, true);
        when(kafkaTemplate.send(TOPIC, userId.toString(), event))
                .thenReturn(CompletableFuture.completedFuture(null));

        // when
        producer.send(event);

        // then
        verify(kafkaTemplate).send(TOPIC, userId.toString(), event);
    }

    @Test
    @DisplayName("Отправка события создания учётных данных: оборачивает ошибку Kafka в KafkaConnectionException")
    void send_whenKafkaFails_shouldThrowKafkaConnectionException() {
        // given
        UUID userId = UUID.randomUUID();
        UserCredentialsCreatedEvent event = new UserCredentialsCreatedEvent(userId, false);
        when(kafkaTemplate.send(TOPIC, userId.toString(), event))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker unavailable")));

        // when
        assertThatThrownBy(() -> producer.send(event))
                .isInstanceOf(KafkaConnectionException.class)
                .hasMessageContaining("broker unavailable")
                .hasCauseInstanceOf(ExecutionException.class);

        // then
        verify(kafkaTemplate).send(TOPIC, userId.toString(), event);
    }
}
