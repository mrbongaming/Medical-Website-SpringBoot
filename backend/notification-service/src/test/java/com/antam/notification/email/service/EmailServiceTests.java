package com.antam.notification.email.service;

import com.antam.notification.email.entity.EmailDelivery;
import com.antam.notification.email.repository.EmailDeliveryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceTests {
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final EmailDeliveryRepository deliveries = mock(EmailDeliveryRepository.class);
    private final EmailService service = new EmailService(sender, deliveries, "noreply@example.com");

    @Test
    void savesSuccessfulDeliveryAndSendsConfiguredMessage() {
        when(deliveries.save(any(EmailDelivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var delivery = service.send("patient@example.com", "Subject", "Body", "WELCOME");

        assertThat(delivery.getStatus()).isEqualTo("SENT");
        org.mockito.ArgumentCaptor<SimpleMailMessage> message =
                org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@example.com");
        assertThat(message.getValue().getTo()).containsExactly("patient@example.com");
        assertThat(message.getValue().getSubject()).isEqualTo("Subject");
        assertThat(message.getValue().getText()).isEqualTo("Body");
        verify(deliveries, times(2)).save(delivery);
    }

    @Test
    void recordsMailFailureWithoutDiscardingDelivery() {
        when(deliveries.save(any(EmailDelivery.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new MailSendException("SMTP unavailable"))
                .when(sender).send(any(SimpleMailMessage.class));

        var delivery = service.send("patient@example.com", "Subject", "Body", "WELCOME");

        assertThat(delivery.getStatus()).isEqualTo("FAILED");
        verify(deliveries, times(2)).save(delivery);
    }
}
