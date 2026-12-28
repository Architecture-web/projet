package com.skillquest.sandbox.domain;

import jakarta.persistence.Embeddable;

/**
 * Limites appliquees au conteneur (diagramme : CodeSubmission "contraint par" 1 politique).
 * @Embeddable : stockee dans la meme ligne que la soumission, pour garder une trace
 * des limites qui ont reellement ete appliquees.
 */
@Embeddable
public class ExecutionSandboxPolicy {

    private Integer maxMemoryMb;
    private Integer maxTimeoutSeconds;
    private Boolean networkAccessAllowed;
    private Boolean allowRootExecution;

    public ExecutionSandboxPolicy() {
    }

    public ExecutionSandboxPolicy(Integer maxMemoryMb, Integer maxTimeoutSeconds,
                                  Boolean networkAccessAllowed, Boolean allowRootExecution) {
        this.maxMemoryMb = maxMemoryMb;
        this.maxTimeoutSeconds = maxTimeoutSeconds;
        this.networkAccessAllowed = networkAccessAllowed;
        this.allowRootExecution = allowRootExecution;
    }

    public Integer getMaxMemoryMb() { return maxMemoryMb; }
    public void setMaxMemoryMb(Integer maxMemoryMb) { this.maxMemoryMb = maxMemoryMb; }

    public Integer getMaxTimeoutSeconds() { return maxTimeoutSeconds; }
    public void setMaxTimeoutSeconds(Integer maxTimeoutSeconds) { this.maxTimeoutSeconds = maxTimeoutSeconds; }

    public Boolean getNetworkAccessAllowed() { return networkAccessAllowed; }
    public void setNetworkAccessAllowed(Boolean networkAccessAllowed) { this.networkAccessAllowed = networkAccessAllowed; }

    public Boolean getAllowRootExecution() { return allowRootExecution; }
    public void setAllowRootExecution(Boolean allowRootExecution) { this.allowRootExecution = allowRootExecution; }
}
