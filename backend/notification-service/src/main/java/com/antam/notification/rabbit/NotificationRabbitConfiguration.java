package com.antam.notification.rabbit;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
@ConditionalOnExpression("'${RABBITMQ_URL:}'.trim().length() > 0")
public class NotificationRabbitConfiguration {
    public static final String EXCHANGE = "antam.notification.events.v1";
    public static final String QUEUE = "antam.notification.email.v1";
    public static final String ROUTING_KEY = "notification.email";

    @Bean
    DirectExchange notificationExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue notificationEmailQueue() {
        return QueueBuilder.durable(QUEUE).build();
    }

    @Bean
    Binding notificationEmailBinding(Queue notificationEmailQueue, DirectExchange notificationExchange) {
        return BindingBuilder.bind(notificationEmailQueue).to(notificationExchange).with(ROUTING_KEY);
    }
}
