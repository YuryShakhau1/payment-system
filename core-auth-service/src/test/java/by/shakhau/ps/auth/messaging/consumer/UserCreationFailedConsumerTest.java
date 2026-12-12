package by.shakhau.ps.auth.messaging.consumer;

import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.core.messaging.event.UserCreationFailedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserCreationFailedConsumerTest {

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private UserCreationFailedConsumer consumer;

    @Test
    void shouldUpdateActiveToFalseWhenUserCreationFailedEventConsumed() {
        UUID userId = UUID.randomUUID();
        UserCreationFailedEvent event = new UserCreationFailedEvent(userId);

        consumer.consume(List.of(event), acknowledgment);

        verify(userCredentialService).updateActive(List.of(userId), false);
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Провал создания пользователя: обновляет всех пользователей из списка событий")
    void consume_whenMultipleEvents_shouldUpdateAllUsers() {
        // given
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        List<UserCreationFailedEvent> events = List.of(
                new UserCreationFailedEvent(firstUserId),
                new UserCreationFailedEvent(secondUserId));

        // when
        consumer.consume(events, acknowledgment);

        // then
        verify(userCredentialService).updateActive(List.of(firstUserId, secondUserId), false);
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Провал создания пользователя: при пустом списке обновляет пустой набор")
    void consume_whenEmptyList_shouldUpdateEmptyCollection() {
        // when
        consumer.consume(List.of(), acknowledgment);

        // then
        verify(userCredentialService).updateActive(List.of(), false);
        verify(acknowledgment).acknowledge();
    }
}
