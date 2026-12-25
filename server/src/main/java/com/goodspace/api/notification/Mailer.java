package com.goodspace.api.notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Sends one plain-text email from the configured sender address. */
@Component
public class Mailer {
    private final JavaMailSender mailSender;
    private final MailSettings settings;

    Mailer(JavaMailSender mailSender, MailSettings settings) {
        this.mailSender = mailSender;
        this.settings = settings;
    }

    public void send(String recipient, String subject, String body) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
        helper.setFrom(settings.from());
        if (settings.hasSupportAddress()) {
            helper.setReplyTo(settings.supportAddress());
        }
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(body);
        mailSender.send(message);
    }
}
