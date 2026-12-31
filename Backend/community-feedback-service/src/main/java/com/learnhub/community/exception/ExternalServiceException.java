package com.learnhub.community.exception;

/** Exception levée lorsqu'un microservice distant renvoie une erreur 5xx ou devient indisponible. */
public class ExternalServiceException extends RuntimeException {
    private final String serviceName;
    private final int remoteStatus;

    public ExternalServiceException(String serviceName, int remoteStatus, String message) {
        super(message);
        this.serviceName = serviceName;
        this.remoteStatus = remoteStatus;
    }

    public String getServiceName() {
        return serviceName;
    }

    public int getRemoteStatus() {
        return remoteStatus;
    }
}
