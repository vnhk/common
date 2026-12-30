package com.bervan.common.service;

import com.bervan.common.onevalue.OneValue;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.search.SearchQueryOption;
import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SearchResponse;
import com.bervan.common.search.model.SortDirection;
import com.bervan.history.model.BaseRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BaseServiceTest {
    private final SearchService search = mock(SearchService.class);
    private final BaseRepository<OneValue, UUID> repository = mock(BaseRepository.class);
    private final BaseService<UUID, OneValue> service = new BaseService<>(repository, search) {};

    private abstract static class OwnedService<T extends BervanOwnedBaseEntity<UUID>> extends BaseService<UUID, T> {
        OwnedService(SearchService search) {
            super(null, search);
        }
    }

    @Test
    void resolvesTheConcreteTypeThroughGenericServicesAndProxySubclasses() {
        class Values extends OwnedService<OneValue> {
            Values(SearchService delegate) { super(delegate); }
        }
        var values = new Values(search) {};
        when(search.<OneValue>search(any(), any())).thenReturn(new SearchResponse<>(List.of(), 0, 0, 0L));
        try (var auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedUserId).thenReturn(UUID.randomUUID());
            values.load(page);
        }
        verify(search).search(argThat(r -> r.criteria.stream().anyMatch(c -> c.attr.equals("[owners].id"))),
                argThat(options -> options.getEntityToFind() == OneValue.class));
    }

    @Test
    void importOnlyUpdatesAccessibleExistingRecordsAndPreservesOriginalIdentity() {
        var existing = OneValue.of("key", "original");
        existing.setId(UUID.randomUUID());
        var incoming = OneValue.of("key", "updated");
        incoming.setId(existing.getId());
        when(repository.findById(existing.getId())).thenReturn(Optional.of(existing));

        try (var auth = mockStatic(AuthService.class)) {
            assertThrows(RuntimeException.class, () -> service.saveIfValid(List.of(incoming)));
            verify(repository, never()).save(any(OneValue.class));
            assertEquals("original", existing.getContent());

            auth.when(() -> AuthService.hasAccess(existing.getOwners())).thenReturn(true);
            var fresh = OneValue.of("new", "value");
            var missing = OneValue.of("missing", "value");
            missing.setId(UUID.randomUUID());
            service.saveIfValid(List.of(incoming, fresh, missing));
            verify(repository).save(same(existing));
            verify(repository).save(same(fresh));
            verify(repository).save(same(missing));
            assertEquals("updated", existing.getContent());
        }
    }
    private final PageRequest page = PageRequest.of(2, 15);

    @Test
    void allQueriesPreserveOwnerAndSoftDeleteFiltersWithoutMutatingCaller() {
        var user = UUID.randomUUID();
        var request = new SearchRequest();
        request.addIdEqualsCriteria("byId", OneValue.class, UUID.randomUUID());
        when(search.<OneValue>search(any(), any())).thenReturn(new SearchResponse<>(List.of(), 0, 0, 17L));
        try (var auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedUserId).thenReturn(user);
            service.load(request, page, "name", SortDirection.DESC, List.of("content"));
            service.load(request, page, "id", SortDirection.ASC);
            service.load(request, page);
            assertEquals(17, service.loadCount(request));
            service.load(page);
            assertEquals(17, service.loadCount());
        }
        var requests = ArgumentCaptor.forClass(SearchRequest.class);
        var options = ArgumentCaptor.forClass(SearchQueryOption.class);
        verify(search, times(6)).search(requests.capture(), options.capture());
        for (int i = 0; i < 6; i++) {
            var criteria = requests.getAllValues().get(i).criteria;
            assertEquals(i < 4 ? 4 : 3, criteria.size());
            assertEquals("[owners].id", criteria.get(0).attr);
            assertEquals(user, criteria.get(0).value);
            assertEquals("deleted", criteria.get(1).attr);
            assertEquals(false, criteria.get(1).value);
            assertEquals("deleted", criteria.get(2).attr);
            assertNull(criteria.get(2).value);
            if (i < 4) assertSame(request.criteria.get(0), criteria.get(3));
            var query = options.getAllValues().get(i);
            assertEquals(OneValue.class, query.getEntityToFind());
            assertEquals(i == 3 || i == 5, query.isCountQuery());
            if (!query.isCountQuery()) {
                assertEquals(2, query.getPage());
                assertEquals(15, query.getPageSize());
                assertEquals(i == 0 ? "name" : "id", query.getSortField());
                assertEquals(i == 0 ? SortDirection.DESC : SortDirection.ASC, query.getSortDirection());
                assertEquals(i == 0 ? List.of("content") : null, query.getColumnsToFetch());
            }
        }
        assertEquals(1, request.criteria.size());
    }

    @Test
    void explicitOwnerOptOutStillFiltersDeletedRows() {
        var request = new SearchRequest();
        request.setAddOwnerCriterion(false);
        when(search.<OneValue>search(any(), any())).thenReturn(new SearchResponse<>(List.of(), 0, 0, 0L));
        service.load(request, page);
        verify(search).search(argThat(r -> r.criteria.size() == 2 &&
                r.criteria.stream().allMatch(c -> c.attr.equals("deleted"))), any());
    }
}
