package com.bervan.common.search;

import com.bervan.common.search.model.SearchCriteria;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class SearchOperationsHelperTest {
    private final From root = mock(From.class, RETURNS_DEEP_STUBS);
    private final CriteriaBuilder builder = mock(CriteriaBuilder.class);
    private final Path path = mock(Path.class);

    @BeforeEach
    void setUp() {
        when(root.getModel().getBindableJavaType()).thenReturn(String.class);
        when(root.get("field")).thenReturn(path);
    }

    @Test
    void preservesStrictAndInclusiveComparisonOperators() {
        var date = LocalDate.of(2026, 1, 1);
        var time = LocalTime.NOON;
        LocalDateTime instant = date.atTime(time);
        SearchOperationsHelper.greaterEqual(root, builder, new SearchCriteria("field", null, 2));
        SearchOperationsHelper.lessEqual(root, builder, new SearchCriteria("field", null, date));
        SearchOperationsHelper.greaterThan(root, builder, new SearchCriteria("field", null, time));
        SearchOperationsHelper.lessThan(root, builder, new SearchCriteria("field", null, instant));
        verify(builder).greaterThanOrEqualTo(path, 2);
        verify(builder).lessThanOrEqualTo(path, date);
        verify(builder).greaterThan(path, time);
        verify(builder).lessThan(path, instant);
        assertThrows(IllegalArgumentException.class, () ->
                SearchOperationsHelper.lessThan(root, builder, new SearchCriteria("field", null, "2")));
    }

    @Test
    void addsOnlyMissingWildcards() {
        SearchOperationsHelper.contains(root, builder, new SearchCriteria("field", null, "%term"));
        SearchOperationsHelper.notContains(root, builder, new SearchCriteria("field", null, "term%"));
        verify(builder).like(path, "%term%");
        verify(builder).notLike(path, "%term%");
    }
}
