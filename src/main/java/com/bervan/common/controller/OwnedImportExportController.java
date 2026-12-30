package com.bervan.common.controller;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.service.BaseService;
import com.bervan.core.model.BaseDTO;
import com.bervan.core.model.BaseModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** Opt in only for resources that expose both JSON transfer operations. */
public abstract class OwnedImportExportController<T extends BervanOwnedBaseEntity<UUID> & BaseModel<UUID>>
        extends BaseOwnedController<T, UUID> {
    private final Class<T> entityType;
    private final Class<? extends BaseDTO<UUID>> exportType;
    private final Class<? extends BaseDTO<UUID>> importType;
    private final String filenamePrefix;

    protected OwnedImportExportController(BaseService<UUID, T> service, BervanDTOMapper mapper,
            EntityConfigValidator validator, Class<T> entityType, Class<? extends BaseDTO<UUID>> dto, String prefix) {
        this(service, mapper, validator, entityType, dto, dto, prefix);
    }

    protected OwnedImportExportController(BaseService<UUID, T> service, BervanDTOMapper mapper,
            EntityConfigValidator validator, Class<T> entityType, Class<? extends BaseDTO<UUID>> exportType,
            Class<? extends BaseDTO<UUID>> importType, String prefix) {
        super(service, mapper, validator, entityType.getSimpleName());
        this.entityType = entityType;
        this.exportType = exportType;
        this.importType = importType;
        this.filenamePrefix = prefix;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam MultiValueMap<String, String> allParams) {
        return super.exportAll(allParams, exportType, filenamePrefix, entityType);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importData(@RequestParam("file") MultipartFile file) {
        return super.importAll(file, importType);
    }
}
