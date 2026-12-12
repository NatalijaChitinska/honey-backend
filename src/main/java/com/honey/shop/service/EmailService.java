package com.honey.shop.service;

import com.honey.shop.domain.ContactMessage;
import com.honey.shop.domain.enumerations.EmailTemplate;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class EmailService {

    private final JavaMailSender javaMailSender;
    private final String sender;
    private final String adminNotificationEmail;
    private static final String EMAIL_REGEX =
            "^[\\w!#$%&'*+/=?`{|}~^-]+(?:\\.[\\w!#$%&'*+/=?`{|}~^-]+)*@(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,6}$";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(EMAIL_REGEX);

    public EmailService(JavaMailSender javaMailSender,
                        @Value("${app.mail.from}") String sender,
                        @Value("${app.mail.admin-notification-email}") String adminNotificationEmail) {
        this.javaMailSender = javaMailSender;
        this.sender = sender;
        this.adminNotificationEmail = adminNotificationEmail == null || adminNotificationEmail.isBlank()
                ? sender
                : adminNotificationEmail;
    }

    @Async("mailTaskExecutor")
    public void sendHtmlEmail(
            Map<String, String> content, EmailTemplate emailTemplate, String email) {
        try {
            MimeMessage mimeMessage = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, StandardCharsets.UTF_8.name());

            String html = renderTemplate(loadTemplate(emailTemplate.getHtmlTemplate()), content);

            helper.setFrom(sender);
            helper.setSubject(emailTemplate.getSubject());
            helper.setText(html, true);
            helper.setTo(email);

            javaMailSender.send(mimeMessage);
        } catch (MessagingException | IOException | MailException e) {
            log.error("Failed to send HTML email using template {}: {}",
                    emailTemplate.getHtmlTemplate(), e.getMessage(), e);
        }
    }

    /** Plain-text notification to the admin inbox. Failures are logged, never thrown. */
    @Async("mailTaskExecutor")
    public void sendAdminNotification(String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(adminNotificationEmail);
        message.setSubject(subject);
        message.setText(body);
        try {
            javaMailSender.send(message);
        } catch (MailException e) {
            log.error("Failed to send admin notification '{}': {}", subject, e.getMessage());
        }
    }

    /**
     * Notifies the admin about a new contact form submission. Plain text (user input is never rendered as HTML).
     * Reply-To is set to the customer so the admin can reply directly. Failures are logged, never thrown.
     */
    @Async("mailTaskExecutor")
    public void sendContactMessageNotification(ContactMessage contact) {
        try {
            MimeMessage mimeMessage = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, StandardCharsets.UTF_8.name());
            helper.setFrom(sender);
            helper.setTo(adminNotificationEmail);
            helper.setReplyTo(contact.getEmail());
            helper.setSubject("Нова порака од контакт формата #" + contact.getId());
            helper.setText(String.format(
                    "Примена е нова порака преку контакт формата.%n%n" +
                            "Име: %s%n" +
                            "Е-пошта: %s%n" +
                            "Тел: %s%n%n" +
                            "Порака:%n%s",
                    contact.getFullName(), contact.getEmail(), contact.getPhoneNumber(), contact.getMessage()),
                    false);
            javaMailSender.send(mimeMessage);
        } catch (MessagingException | MailException e) {
            log.error("Failed to send contact message notification for message {}: {}",
                    contact.getId(), e.getMessage());
        }
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");

    /**
     * Single-pass placeholder substitution: inserted values are never re-scanned, so a value that
     * itself contains "{{something}}" cannot trigger another substitution. Unknown placeholders are kept.
     * Values must already be HTML-escaped by the caller where they come from user input.
     */
    static String renderTemplate(String template, Map<String, String> content) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = content.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value != null ? value : matcher.group()));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private String loadTemplate(String fileName) throws IOException {
        ClassPathResource resource = new ClassPathResource("templates/" + fileName);
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
