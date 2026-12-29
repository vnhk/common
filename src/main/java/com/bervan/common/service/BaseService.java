package com.bervan.common.service;


import com.bervan.common.model.BervanBaseEntity;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.model.PersistableData;
import com.bervan.common.search.SearchQueryOption;
import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SortDirection;
import com.bervan.history.model.BaseRepository;
import com.bervan.ieentities.ExcelIEEntity;
import com.bervan.logging.JsonLogger;
import jakarta.annotation.security.RolesAllowed;
import jakarta.persistence.Entity;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.*;

public abstract class BaseService<ID extends Serializable, T extends PersistableData<ID>> {
    protected final SearchService searchService;
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "common");
    private final Class<T> entityType;
    protected BaseRepository<T, ID> repository;

    protected BaseService(BaseRepository<T, ID> repository, SearchService searchService) {
        this.repository = repository;
        this.searchService = searchService;

        this.entityType = (Class<T>) ((ParameterizedType) getGenericBaseServiceSuperclass()).getActualTypeArguments()[1];
    }

    private Type getGenericBaseServiceSuperclass() {
        Class aClass = getClass();
        Class genericSuperclass = null;
        do {
            genericSuperclass = aClass.getSuperclass();
            if (genericSuperclass == Object.class) {
                throw new RuntimeException("Class is not an instance of BaseService");
            }

            if (genericSuperclass == BaseService.class) {
                return aClass.getGenericSuperclass();
            }

            aClass = genericSuperclass;
        } while (true);
    }

    public void save(List<T> data) {
        for (T datum : data) {
            save(datum);
        }
    }

    public T save(T data) {
        return repository.save(data);
    }

    public Set<T> load(Pageable pageable) {
        return loadPage(new SearchRequest(), pageable);
    }

    public List<T> load(SearchRequest request, Pageable pageable, String sortField, SortDirection sortDirection, List<String> columnsToFetch) {
        return loadRows(request, pageable, sortField, sortDirection, columnsToFetch);
    }

    public List<T> load(SearchRequest request, Pageable pageable, String sortField, SortDirection sortDirection) {
        return loadRows(request, pageable, sortField, sortDirection, null);
    }

    public Set<T> load(SearchRequest request, Pageable pageable) {
        return loadPage(request, pageable);
    }

    private Set<T> loadPage(SearchRequest request, Pageable pageable) {
        return new HashSet<>(loadRows(request, pageable, "id", SortDirection.ASC, null));
    }

    private List<T> loadRows(SearchRequest request, Pageable pageable, String sortField,
                             SortDirection direction, List<String> columns) {
        SearchRequest scoped = buildLoadSearchRequestData(request);
        SearchQueryOption options = new SearchQueryOption((Class<? extends BervanBaseEntity>) entityType);
        options.setSortField(sortField);
        options.setColumnsToFetch(columns);
        options.setSortDirection(direction);
        options.setPage(pageable.getPageNumber());
        options.setPageSize(pageable.getPageSize());
        options.isCountQuery(false);
        return searchService.<T>search(scoped, options).getResultList();
    }

    //to do - it should load related entities
    public Optional<T> loadById(ID id) {
        SearchRequest request = new SearchRequest();
        request.addIdEqualsCriteria("ID_GROUP", entityType, id);
        Set<T> result = load(request, Pageable.ofSize(1));

        if (result.size() != 1) {
            log.error("Element not found by id, expected 1 found: {}", result.size());
            return Optional.empty();
        } else {
            return Optional.of(result.iterator().next());
        }
    }

    public long loadCount(SearchRequest request) {
        return countRows(request);
    }

    public long loadCount() {
        return countRows(new SearchRequest());
    }

    private long countRows(SearchRequest request) {
        SearchRequest scoped = buildLoadSearchRequestData(request);
        SearchQueryOption options = new SearchQueryOption((Class<? extends BervanBaseEntity>) entityType);
        options.isCountQuery(true);
        return searchService.<T>search(scoped, options).getAllFound();
    }

    private SearchRequest buildLoadSearchRequestData(SearchRequest request) {
        SearchRequest searchRequest = new SearchRequest();

        if (!request.containsGroup(SearchRequest.OWNER_ACCESS_GROUP) && request.isAddOwnerCriterion() && BervanOwnedBaseEntity.class.isAssignableFrom(entityType)) {
            searchRequest.addOwnerAccessCriteria(entityType);
        }

        if (Arrays.stream(entityType.getDeclaredFields()).peek(e -> e.setAccessible(true)).anyMatch(e -> e.getName().equals("deleted"))) {
            searchRequest.addDeletedFalseCriteria(entityType);
        }

        searchRequest.merge(request);
        return searchRequest;
    }

    public void delete(T item) {
        item.setDeleted(true);
        save(item);
    }

    public void deleteById(ID id) {
        delete(repository.findById(id).get());
    }

    @RolesAllowed("USER")
    @Transactional
    public void saveIfValid(List<? extends ExcelIEEntity<ID>> objects) {
        try {
            List<? extends ExcelIEEntity<ID>> list = objects.stream()
                    .filter(e -> entityType.isInstance(e))
                    .toList();
            log.debug("Filtered values to be imported: " + list.size());

            for (ExcelIEEntity<ID> excelIEEntity : list) {
                T existing = excelIEEntity.getId() == null ? null : repository.findById(excelIEEntity.getId()).orElse(null);
                if (existing == null) {
                    repository.save((T) excelIEEntity);
                    continue;
                }
                if (existing instanceof BervanOwnedBaseEntity<?> owned && !AuthService.hasAccess(owned.getOwners())) {
                    throw new RuntimeException("User is trying to update item that does not belong to him! ID=" + existing.getId());
                }
                checkDifferencesAndUpdate(existing, (T) excelIEEntity);
                repository.save(existing);
            }
        } catch (Exception e) {
            log.error("Unable to perform safeIfValid", e);
            throw new RuntimeException("Unable to perform safeIfValid");
        }
        log.info("Import successful!");
    }

    private void checkDifferencesAndUpdate(T inDbItem, T newItem) throws IllegalAccessException {
        List<Field> declaredFields = getNonEntityFields(inDbItem.getClass());
        for (Field declaredField : declaredFields) {
            declaredField.setAccessible(true);
            if (!Objects.equals(declaredField.get(inDbItem), declaredField.get(newItem))) {
                declaredField.set(inDbItem, declaredField.get(newItem));
            }
            declaredField.setAccessible(false);
        }
    }

    private List<Field> getNonEntityFields(Class<?> clazz) {
        List<Field> nonEntityFields = new ArrayList<>();

        for (Field field : clazz.getDeclaredFields()) {
            if (!isEntityClass(field.getType())) {
                nonEntityFields.add(field);
            }
        }

        return nonEntityFields;
    }

    private boolean isEntityClass(Class<?> type) {
        return type.isAnnotationPresent(Entity.class);
    }

    public T findById(ID id) {
        return repository.findById(id).orElse(null);
    }

    public List<T> loadById(Set<ID> ids) {
        return repository.findAllById(ids);
    }
}
