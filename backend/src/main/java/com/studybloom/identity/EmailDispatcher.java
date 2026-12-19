package com.studybloom.identity;

import com.studybloom.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(EmailDispatcher.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AppProperties appProperties;

    public EmailDispatcher(ObjectProvider<JavaMailSender> mailSenderProvider, AppProperties appProperties) {
        this.mailSenderProvider = mailSenderProvider;
        this.appProperties = appProperties;
    }

    public void sendVerificationEmail(String recipientEmail, String rawToken) {
        String link = appProperties.frontendUrl() + "/login?verifyToken=" + rawToken;
        sendOrSkip(
                recipientEmail,
                "Verify your StudyBloom account",
                "Welcome to StudyBloom!\n\nVerify your email by opening:\n" + link + "\n\nThis link expires in 24 hours."
        );
    }

    public void sendPasswordResetEmail(String recipientEmail, String rawToken) {
        String link = appProperties.frontendUrl() + "/reset-password?token=" + rawToken;
        sendOrSkip(
                recipientEmail,
                "Reset your StudyBloom password",
                "A password reset was requested for your StudyBloom account.\n\nReset your password here:\n"
                        + link + "\n\nThis link expires in 30 minutes."
        );
    }

    private void sendOrSkip(String to, String subject, String body) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (appProperties.mail() == null || !appProperties.mail().enabled() || sender == null) {
            log.info("Mail delivery disabled; skipped sending '{}' notification.", subject);
            return;
        }
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(appProperties.mail().from());
        msg.setTo(to);
        msg.setSubject(subject);
        msg.setText(body);
        sender.send(msg);
    }
}
