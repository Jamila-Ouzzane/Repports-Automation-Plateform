package com.automation.reporting.schedule;

import com.automation.reporting.report.ReportContent;
import com.automation.reporting.report.ReportService.GeneratedReport;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Sends a generated report by email: the file attached, the headline indicators in the body. */
@Component
public class ReportMailer {

    private final JavaMailSender sender;
    private final MailProperties properties;

    public ReportMailer(JavaMailSender sender, MailProperties properties) {
        this.sender = sender;
        this.properties = properties;
    }

    /** @throws org.springframework.mail.MailException if the email cannot be sent */
    public void send(List<String> recipients, GeneratedReport report) {
        ReportContent content = report.content();
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(properties.from());
            helper.setTo(recipients.toArray(String[]::new));
            helper.setSubject(content.type().label() + " – " + content.periodLabel());
            helper.setText(plainText(content), html(content));
            helper.addAttachment(report.filename(), new ByteArrayResource(report.bytes()),
                    report.format().contentType());
        } catch (MessagingException e) {
            throw new MailPreparationException("Préparation de l'e-mail impossible", e);
        }
        sender.send(message);
    }

    private String plainText(ReportContent content) {
        StringBuilder text = new StringBuilder();
        text.append("Bonjour,\n\nVeuillez trouver ci-joint le ").append(content.type().label().toLowerCase())
                .append(" (").append(content.periodLabel()).append(").\n\n");
        for (ReportContent.Tile tile : content.tiles()) {
            text.append("- ").append(tile.label()).append(" : ").append(tile.value());
            if (tile.note() != null && !tile.note().isBlank()) {
                text.append(" (").append(tile.note()).append(")");
            }
            if (tile.alert()) {
                text.append(" ⚠ sous l'objectif");
            }
            text.append('\n');
        }
        text.append("\nCe message est envoyé automatiquement par la plateforme de reporting.");
        if (!properties.baseUrl().isBlank()) {
            text.append("\nHistorique des rapports : ").append(historyUrl());
        }
        return text.toString();
    }

    private String html(ReportContent content) {
        StringBuilder html = new StringBuilder();
        html.append("<div style=\"font-family:Segoe UI,Arial,sans-serif;font-size:14px;color:#1f2937\">")
                .append("<p>Bonjour,</p><p>Veuillez trouver ci-joint le <b>")
                .append(esc(content.type().label().toLowerCase())).append("</b> (").append(esc(content.periodLabel()))
                .append(").</p>")
                .append("<table style=\"border-collapse:collapse\" cellpadding=\"6\">");
        for (ReportContent.Tile tile : content.tiles()) {
            String color = tile.alert() ? "#B42318" : "#1F4E8C";
            html.append("<tr><td style=\"border-bottom:1px solid #e5e7eb\">").append(esc(tile.label()))
                    .append("</td><td style=\"border-bottom:1px solid #e5e7eb;font-weight:bold;color:").append(color)
                    .append("\">").append(esc(tile.value())).append("</td><td style=\"border-bottom:1px solid #e5e7eb;color:#6b7280\">")
                    .append(tile.note() == null ? "" : esc(tile.note())).append("</td></tr>");
        }
        html.append("</table>")
                .append("<p style=\"color:#6b7280;font-size:12px\">Ce message est envoyé automatiquement par la plateforme de reporting.");
        if (!properties.baseUrl().isBlank()) {
            html.append(" <a href=\"").append(esc(historyUrl())).append("\">Historique des rapports</a>");
        }
        return html.append("</p></div>").toString();
    }

    private String historyUrl() {
        String base = properties.baseUrl();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/reports";
    }

    private static String esc(String text) {
        return HtmlUtils.htmlEscape(text);
    }
}
