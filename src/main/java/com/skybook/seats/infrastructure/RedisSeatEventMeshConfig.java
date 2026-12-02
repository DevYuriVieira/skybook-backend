package com.skybook.seats.infrastructure;

import com.skybook.seats.application.SeatEventBroadcaster;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
@ConditionalOnBean(RedisConnectionFactory.class)
@ConditionalOnProperty(name = "skybook.redis.mesh-enabled", havingValue = "true", matchIfMissing = true)
public class RedisSeatEventMeshConfig {

    @Bean
    public RedisMessageListenerContainer seatEventRedisListenerContainer(
            RedisConnectionFactory connectionFactory,
            SeatEventBroadcaster seatEventBroadcaster
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        MessageListener listener = (message, pattern) ->
                seatEventBroadcaster.handleMeshMessage(new String(message.getBody(), StandardCharsets.UTF_8));
        container.addMessageListener(listener, new ChannelTopic(SeatEventBroadcaster.SEAT_EVENTS_CHANNEL));
        return container;
    }
}
