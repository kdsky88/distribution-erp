package com.portfolio.erp.common;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;

/** ADR-12: 목록 동적 필터용 Specification 조각. 값이 null/빈 문자열이면 null(조건 없음)을 돌려준다. */
public final class Specs {
    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private Specs() {}

    /** path는 "supplier.id"처럼 점으로 연관을 탈 수 있다. */
    public static <T> Specification<T> eq(String path, Object value) {
        return value == null ? null : (root, q, cb) -> cb.equal(path(root, path), value);
    }

    public static <T> Specification<T> in(String path, Collection<?> values) {
        return values == null ? null : (root, q, cb) -> path(root, path).in(values);
    }

    /** 여러 경로 중 하나라도 keyword를 대소문자 무시 부분일치. */
    public static <T> Specification<T> keyword(String keyword, String... paths) {
        if (keyword == null || keyword.isBlank()) return null;
        String pattern = likePattern(keyword);
        return (root, q, cb) -> cb.or(Arrays.stream(paths)
                .map(p -> cb.like(cb.lower(path(root, p)), pattern, '\\'))
                .toArray(Predicate[]::new));
    }

    /** 소문자 부분일치 LIKE 패턴. %, _, 역슬래시는 문자 그대로 매칭되도록 이스케이프 (LIKE ... ESCAPE 역슬래시와 함께 쓴다). */
    public static String likePattern(String keyword) {
        String k = keyword == null ? "" : keyword.trim().toLowerCase();
        return "%" + k.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** 업무일자(DATE) 컬럼, 양 끝 포함. */
    public static <T> Specification<T> dateBetween(String path, LocalDate from, LocalDate to) {
        return (root, q, cb) -> {
            Path<LocalDate> p = path(root, path);
            if (from != null && to != null) return cb.between(p, from, to);
            if (from != null) return cb.greaterThanOrEqualTo(p, from);
            if (to != null) return cb.lessThanOrEqualTo(p, to);
            return null;
        };
    }

    /** 업무일자가 없는 엔티티(이력·조정·감사)는 createdAt의 서울 기준 날짜로 거른다. */
    public static <T> Specification<T> createdBetween(LocalDate from, LocalDate to) {
        return (root, q, cb) -> {
            Path<OffsetDateTime> p = root.get("createdAt");
            Predicate fromP = from == null ? null : cb.greaterThanOrEqualTo(p, from.atStartOfDay(SEOUL).toOffsetDateTime());
            Predicate toP = to == null ? null : cb.lessThan(p, to.plusDays(1).atStartOfDay(SEOUL).toOffsetDateTime());
            if (fromP != null && toP != null) return cb.and(fromP, toP);
            return fromP != null ? fromP : toP;
        };
    }

    @SuppressWarnings("unchecked")
    private static <Y> Path<Y> path(Root<?> root, String dotted) {
        Path<?> p = root;
        for (String part : dotted.split("\\.")) p = p.get(part);
        return (Path<Y>) p;
    }
}
