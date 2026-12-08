package by.shakhau.ps.auth.messaging.producer;

import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.messaging.event.UserCredentialsCreatedEvent;
import by.shakhau.ps.core.service.exception.KafkaConnectionException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RegisteredUserCredentialsProducer {

    private static final String TOPIC = "user.credentials.registered";
    private final KafkaTemplate<String, UserCreatedEvent> template;

    public void send(UserCreatedEvent event) {
        try {
            template.send(TOPIC, event.getUserId().toString(), event).get();
        } catch (Exception e) {
            throw new KafkaConnectionException(e.getMessage(), e);
        }
    }
}
