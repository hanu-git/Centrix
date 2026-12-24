package com.goodspace.api.user;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AccountTypeConverterTest {
    private final AccountTypeConverter converter = new AccountTypeConverter();

    @Test
    void storesResidentialAndCorporateAsSingleLetterCodes() {
        assertEquals("R", converter.convertToDatabaseColumn(AccountType.RESIDENTIAL_COMMUNITY));
        assertEquals("C", converter.convertToDatabaseColumn(AccountType.CORPORATE));
    }

    @Test
    void readsSingleLetterCodes() {
        assertEquals(AccountType.RESIDENTIAL_COMMUNITY, converter.convertToEntityAttribute("R"));
        assertEquals(AccountType.CORPORATE, converter.convertToEntityAttribute("C"));
    }
}
