package com.bervan.common.controller;

import com.bervan.common.config.BervanViewConfig;
import com.bervan.common.config.ClassViewAutoConfigColumn;
import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.service.BaseService;
import com.bervan.logging.LogEntity;
import com.bervan.logging.api.LogDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BaseControllerTest {
    private final BaseService<Long, LogEntity> service = mock(BaseService.class);
    private final BervanDTOMapper mapper = mock(BervanDTOMapper.class);
    private final LogEntity stored = new LogEntity();
    private final LogEntity mapped = new LogEntity();
    private final LogDto input = new LogDto();
    private BaseController<LogEntity, Long> controller;

    @BeforeEach
    void setUp() {
        var config = new BervanViewConfig();
        var column = new ClassViewAutoConfigColumn();
        column.setRequired(true);
        column.setDisplayName("Message");
        config.put("Log", Map.of("message", column));
        controller = new BaseController<>(service, mapper, new EntityConfigValidator(config), "Log") {};
        input.setId(42L);
        stored.setId(42L);
        stored.setMessage("original");
        stored.setJson("private field");
        stored.setRoute("/old");
        mapped.setId(100L);
        mapped.setClassName("changed");
        when(service.loadById(42L)).thenReturn(Optional.of(stored));
        when(mapper.map(input)).thenReturn(mapped);
        when(service.save(stored)).thenReturn(stored);
    }

    @Test
    void patchSkipsMissingFieldsAndNeverOverwritesIdentityOrNonDtoData() {
        assertEquals(200, controller.patchUpdate(input).getStatusCode().value());
        assertEquals("original", stored.getMessage());
        assertEquals("/old", stored.getRoute());
        assertSavedFields();
    }

    @Test
    void fullUpdateValidatesRequiredFieldsBeforeChangingOriginal() {
        assertEquals(400, controller.update(input).getStatusCode().value());
        assertNull(stored.getClassName());
        verify(service, never()).save(any(LogEntity.class));
    }

    @Test
    void fullUpdateCanClearAnOptionalField() {
        mapped.setMessage("updated");
        assertEquals(200, controller.update(input).getStatusCode().value());
        assertEquals("updated", stored.getMessage());
        assertNull(stored.getRoute());
        assertSavedFields();
    }

    @Test
    void absentOrInvisibleIdsDoNotReachMappingOrSave() {
        input.setId(null);
        assertEquals(400, controller.update(input).getStatusCode().value());
        input.setId(99L);
        assertEquals(404, controller.patchUpdate(input).getStatusCode().value());
        verifyNoInteractions(mapper);
        verify(service, never()).save(any(LogEntity.class));
    }

    private void assertSavedFields() {
        assertEquals(42L, stored.getId());
        assertEquals("private field", stored.getJson());
        assertEquals("changed", stored.getClassName());
        verify(service).save(same(stored));
    }
}
