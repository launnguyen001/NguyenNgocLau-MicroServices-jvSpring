package com.example.order_service.integration;

import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

@Component
public class OrderEmailSender {
  private final JavaMailSender mail;
  private final String fromAddress;
  private final String fromName;

  public OrderEmailSender(JavaMailSender mail,
      @Value("${app.mail.from-address}") String fromAddress,
      @Value("${app.mail.from-name}") String fromName) {
    this.mail = mail;
    this.fromAddress = fromAddress;
    this.fromName = fromName;
  }

  public void send(String recipient, String subject, String body) {
    if (recipient == null || recipient.isBlank()) return;
    try {
      var message = mail.createMimeMessage();
      var helper = new MimeMessageHelper(message, false, "UTF-8");
      helper.setFrom(new InternetAddress(fromAddress, fromName));
      helper.setTo(recipient);
      helper.setSubject(subject);
      helper.setText(body, false);
      mail.send(message);
    } catch (Exception ex) {
      throw new IllegalStateException("Could not send order notification email.", ex);
    }
  }
}
