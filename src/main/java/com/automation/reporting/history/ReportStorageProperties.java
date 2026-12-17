package com.automation.reporting.history;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Where generated report files are kept. */
@ConfigurationProperties("app.reports")
public record ReportStorageProperties(@DefaultValue("./data/reports") Path storageDir) {
}
