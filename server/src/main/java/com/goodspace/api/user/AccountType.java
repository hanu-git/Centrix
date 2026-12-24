package com.goodspace.api.user;

public enum AccountType {
    RESIDENTIAL_COMMUNITY("R"),
    CORPORATE("C");

    private final String databaseCode;

    AccountType(String databaseCode) {
        this.databaseCode = databaseCode;
    }

    public String getDatabaseCode() {
        return databaseCode;
    }
}
