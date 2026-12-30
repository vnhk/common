package com.bervan.common.controller;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.service.BaseService;
import com.bervan.core.model.BaseDTO;
import com.bervan.core.model.BaseModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/** Standard detail and soft-delete routes for resources with import and export. */
public abstract class OwnedResourceController<T extends BervanOwnedBaseEntity<UUID> & BaseModel<UUID>,
        D extends BaseDTO<UUID>> extends OwnedImportExportController<T> {
    private final Class<D> detailType;

    protected OwnedResourceController(BaseService<UUID, T> service, BervanDTOMapper mapper,
            EntityConfigValidator validator, Class<T> type, Class<D> dto, String prefix) {
        this(service, mapper, validator, type, dto, dto, prefix);
    }

    protected OwnedResourceController(BaseService<UUID, T> service, BervanDTOMapper mapper,
            EntityConfigValidator validator, Class<T> type, Class<D> detailType,
            Class<? extends BaseDTO<UUID>> transferType, String prefix) {
        super(service, mapper, validator, type, transferType, prefix);
        this.detailType = detailType;
    }

    @GetMapping("/{id}")
    public ResponseEntity<D> getById(@PathVariable UUID id) {
        return super.getById(id, detailType);
    }

    @Override
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        return super.delete(id);
    }
}
