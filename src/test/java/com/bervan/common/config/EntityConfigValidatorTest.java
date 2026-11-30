package com.bervan.common.config;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EntityConfigValidatorTest {
    @Test
    void validatesDecimalBoundsFromConfiguration() {
        ClassViewAutoConfigColumn rate = new ClassViewAutoConfigColumn();
        rate.setField("rate");
        rate.setDisplayName("Rate");
        rate.setDataType(ColumnDataType.NUMBER.toString());
        rate.setMin(new BigDecimal("0.01"));
        rate.setMax(new BigDecimal("100"));

        BervanViewConfig config = new BervanViewConfig();
        config.put("Investment", Map.of("rate", rate));
        EntityConfigValidator validator = new EntityConfigValidator(config);

        assertTrue(validator.validate("Investment", Map.of("rate", new BigDecimal("0.01"))).isEmpty());
        assertTrue(validator.validate("Investment", Map.of("rate", new BigDecimal("100"))).isEmpty());
        assertEquals("Rate must be a number between 0.01 and 100",
                validator.validate("Investment", Map.of("rate", new BigDecimal("0.009"))).get(0).message());
        assertEquals("Rate must be a number between 0.01 and 100",
                validator.validate("Investment", Map.of("rate", new BigDecimal("100.01"))).get(0).message());
    }
}
