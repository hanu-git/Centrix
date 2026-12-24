package com.goodspace.api.user;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class AccountTypeConverter implements AttributeConverter<AccountType, String> {
    @Override
    public String convertToDatabaseColumn(AccountType accountType) {
        return accountType == null ? null : accountType.getDatabaseCode();
    }

    @Override
    public AccountType convertToEntityAttribute(String databaseCode) {
        if (databaseCode == null) {
            return null;
        }
        return switch (databaseCode) {
            case "R" -> AccountType.RESIDENTIAL_COMMUNITY;
            case "C" -> AccountType.CORPORATE;
            default -> throw new IllegalArgumentException("Unknown account type code: " + databaseCode);
        };
    }
}
