package com.axia.starter.json;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperatorJsonTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @ParameterizedTest
    @EnumSource(SearchOperator.class)
    void serializesSearchOperatorsUsingTheirWireValue(SearchOperator operator) throws Exception {
        assertEquals('"' + operator.value() + '"', objectMapper.writeValueAsString(operator));
    }

    @ParameterizedTest
    @EnumSource(SearchOperator.class)
    void deserializesSearchOperatorsCaseInsensitively(SearchOperator operator) throws Exception {
        assertEquals(operator, objectMapper.readValue('"' + operator.value().toUpperCase() + '"', SearchOperator.class));
    }

    @ParameterizedTest
    @EnumSource(LogicalOperator.class)
    void serializesLogicalOperatorsInLowercase(LogicalOperator operator) throws Exception {
        assertEquals('"' + operator.value() + '"', objectMapper.writeValueAsString(operator));
    }

    @ParameterizedTest
    @EnumSource(LogicalOperator.class)
    void deserializesLogicalOperatorsCaseInsensitively(LogicalOperator operator) throws Exception {
        assertEquals(operator, objectMapper.readValue('"' + operator.name().toLowerCase() + '"', LogicalOperator.class));
    }

    @Test
    void deserializesSearchOperatorsFromEnumNames() throws Exception {
        assertEquals(SearchOperator.EQUALS, objectMapper.readValue("\"EQUALS\"", SearchOperator.class));
        assertEquals(SearchOperator.GREATER_THAN_OR_EQUAL, SearchOperator.fromValue("GREATER_THAN_OR_EQUAL"));
    }

    @Test
    void acceptsNullOperatorValues() throws Exception {
        assertNull(objectMapper.readValue("null", SearchOperator.class));
        assertNull(objectMapper.readValue("null", LogicalOperator.class));
        assertNull(SearchOperator.fromValue(null));
        assertNull(LogicalOperator.fromValue(null));
    }

    @Test
    void rejectsUnknownOperatorValues() {
        assertThrows(Exception.class, () -> objectMapper.readValue("\"unknown\"", SearchOperator.class));
        assertThrows(Exception.class, () -> objectMapper.readValue("\"xor\"", LogicalOperator.class));
        assertThrows(IllegalArgumentException.class, () -> SearchOperator.fromValue("unknown"));
        assertThrows(IllegalArgumentException.class, () -> LogicalOperator.fromValue("xor"));
    }
}
