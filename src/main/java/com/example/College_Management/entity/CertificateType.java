package com.example.College_Management.entity;

/**
 * Official institutional certificate categories generated for students.
 */
public enum CertificateType {
    TRANSFER_CERTIFICATE("Transfer Certificate (TC)"),
    CHARACTER_CERTIFICATE("Character Certificate (CC)");

    private final String label;

    CertificateType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
