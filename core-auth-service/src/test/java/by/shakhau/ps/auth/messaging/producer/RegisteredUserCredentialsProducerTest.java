package by.shakhau.ps.auth.messaging.producer;

import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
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
class RegisteredUserCredentialsProducerTest {

    private static final String TOPIC = "user.credentials.registered";

    @Mock
    private KafkaTemplate<String, UserCreatedEvent> kafkaTemplate;

    @InjectMocks
    private RegisteredUserCredentialsProducer producer;

    @Test
    @DisplayName("Отправка события регистрации: публикует событие в топик с ключом userId")
    void send_whenEventProvided_shouldSendEventWithUserIdKey() {
        // given
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = new UserCreatedEvent();
        event.setUserId(userId);
        when(kafkaTemplate.send(TOPIC, userId.toString(), event))
                .thenReturn(CompletableFuture.completedFuture(null));

        // when
        producer.send(event);

        // then
        verify(kafkaTemplate).send(TOPIC, userId.toString(), event);
    }

    @Test
    @DisplayName("Отправка события регистрации: оборачивает ошибку Kafka в KafkaConnectionException")
    void send_whenKafkaFails_shouldThrowKafkaConnectionException() {
        // given
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = new UserCreatedEvent();
        event.setUserId(userId);
        when(kafkaTemplate.send(TOPIC, userId.toString(), event))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("kafka is down")));

        // when
        assertThatThrownBy(() -> producer.send(event))
                .isInstanceOf(KafkaConnectionException.class)
                .hasMessageContaining("kafka is down")
                .hasCauseInstanceOf(ExecutionException.class);

        // then
        verify(kafkaTemplate).send(TOPIC, userId.toString(), event);
    }
}
