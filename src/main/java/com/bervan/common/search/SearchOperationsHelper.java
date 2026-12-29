package com.bervan.common.search;

import com.bervan.common.search.model.SearchCriteria;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;

public class SearchOperationsHelper {

    public static Predicate notLike(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.notLike(getExpression(root, entityCriterion.getField()), String.valueOf(entityCriterion.getValue()));
    }

    public static Predicate notEqual(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.notEqual(getExpression(root, entityCriterion.getField()), entityCriterion.getValue());
    }

    public static Predicate equal(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.equal(getExpression(root, entityCriterion.getField()), entityCriterion.getValue());
    }

    public static Predicate isNull(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.isNull(getExpression(root, entityCriterion.getField()));
    }

    public static Predicate isNotNull(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.isNotNull(getExpression(root, entityCriterion.getField()));
    }

    public static Predicate like(From root, CriteriaBuilder criteriaBuilder, SearchCriteria entityCriterion) {
        return criteriaBuilder.like(getExpression(root, entityCriterion.getField()), String.valueOf(entityCriterion.getValue()));
    }

    public static Path<String> getExpression(From root, String field) {
        String[] subObjects = field.split("\\.");
        String fst = subObjects[0];
        int i = 1;
        String entityName = root.getModel().getBindableJavaType().getSimpleName();

        if (fst.equalsIgnoreCase(entityName)) {
            fst = subObjects[1];
            i = 2;
        }

        Path<String> objectPath = root.get(fst);

        for (; i < subObjects.length; i++) {
            objectPath = objectPath.get(subObjects[i]);
        }


        return objectPath;
    }

    public static Predicate in(From root, SearchCriteria entityCriterion) {
        Object value = entityCriterion.getValue();
        return getExpression(root, entityCriterion.getField()).in(((Collection) value));
    }

    public static Predicate notIn(From root, SearchCriteria entityCriterion) {
        Object value = entityCriterion.getValue();
        return getExpression(root, entityCriterion.getField()).in(((Collection) value)).not();
    }

    private static Comparable comparableValue(SearchCriteria criterion, String operation) {
        Object value = criterion.getValue();
        if (value instanceof Number || value instanceof LocalDate || value instanceof LocalTime || value instanceof LocalDateTime) {
            return (Comparable) value;
        }
        throw new IllegalArgumentException("Unsupported type for " + operation + " operation: " + value.getClass());
    }

    public static Predicate greaterEqual(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        Path path = getExpression(root, criterion.getField());
        return builder.greaterThanOrEqualTo(path, comparableValue(criterion, "greaterEqual"));
    }

    public static Predicate lessEqual(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        Path path = getExpression(root, criterion.getField());
        return builder.lessThanOrEqualTo(path, comparableValue(criterion, "lessEqual"));
    }

    public static Predicate greaterThan(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        Path path = getExpression(root, criterion.getField());
        return builder.greaterThan(path, comparableValue(criterion, "greaterThan"));
    }

    public static Predicate lessThan(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        Path path = getExpression(root, criterion.getField());
        return builder.lessThan(path, comparableValue(criterion, "lessThan"));
    }

    private static void addWildcards(SearchCriteria criterion) {
        String value = String.valueOf(criterion.getValue());
        // The query translator may already have added wildcards.
        if (!value.startsWith("%")) value = "%" + value;
        if (!value.endsWith("%")) value += "%";
        criterion.setValue(value);
    }

    public static Predicate contains(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        addWildcards(criterion);
        return like(root, builder, criterion);
    }

    public static Predicate notContains(From root, CriteriaBuilder builder, SearchCriteria criterion) {
        addWildcards(criterion);
        return notLike(root, builder, criterion);
    }
}
