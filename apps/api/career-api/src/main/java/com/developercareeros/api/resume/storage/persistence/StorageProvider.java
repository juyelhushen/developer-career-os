package com.developercareeros.api.resume.storage.persistence;

public enum StorageProvider {
    S3((short) 1);

    private final short protocolCode;

    StorageProvider(short protocolCode) {
        this.protocolCode = protocolCode;
    }

    public short protocolCode() {
        return protocolCode;
    }
}
