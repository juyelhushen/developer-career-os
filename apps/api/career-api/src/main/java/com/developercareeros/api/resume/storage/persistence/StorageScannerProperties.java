package com.developercareeros.api.resume.storage.persistence;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "app.resume-scan")
public class StorageScannerProperties {
    private boolean enabled;
    private String jdbcUrl;
    private String username;
    private String password;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getJdbcUrl() { return jdbcUrl; }
    public void setJdbcUrl(String jdbcUrl) { this.jdbcUrl = jdbcUrl; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public void requireSettings() {
        if (!enabled) {
            throw new StorageScanEvidenceUnavailableException("Trusted scan evidence is not enabled.");
        }
        if (!StringUtils.hasText(jdbcUrl) || !StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new StorageScanEvidenceUnavailableException("Trusted scanner database identity is unavailable.");
        }
    }
}
