package com.automation.reporting.schedule;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Sender of the report emails, and the address of the platform (for the link in the email;
 * empty = no link).
 */
@ConfigurationProperties("app.mail")
public record MailProperties(@DefaultValue("reporting@localhost") String from,
                             @DefaultValue("") String baseUrl) {
}
