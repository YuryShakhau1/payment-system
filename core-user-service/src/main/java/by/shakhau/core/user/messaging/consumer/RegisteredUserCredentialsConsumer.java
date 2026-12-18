package by.shakhau.core.user.messaging.consumer;

import by.shakhau.core.user.messaging.mapper.UserEventMapper;
import by.shakhau.core.user.service.UserService;
import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import lombok.AllArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@AllArgsConstructor
public class RegisteredUserCredentialsConsumer {

    private static final String TOPIC = "user.credentials.registered";

    private final UserEventMapper userEventMapper;
    private final UserService userService;

    @KafkaListener(topics = TOPIC, groupId = "user-service")
    public void consume(List<UserCreatedEvent> events, Acknowledgment ack) {
        for (UserCreatedEvent event : events) {
            if (!userService.existsById(event.getUserId())) {
                userService.create(userEventMapper.toUser(event, true));
            }
        }

        ack.acknowledge();
    }
}
