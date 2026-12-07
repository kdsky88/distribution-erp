package com.portfolio.erp.common;

import com.portfolio.erp.common.error.BusinessException;

import java.util.HashSet;
import java.util.List;

public final class Checks {
    private Checks() {}

    /** 문서 라인의 품목/주문라인 중복 금지 (DB UNIQUE 전에 400으로 알려준다). */
    public static void requireDistinct(List<Long> ids, String label) {
        if (new HashSet<>(ids).size() != ids.size()) throw BusinessException.invalid(label + "이(가) 중복된 라인이 있습니다.");
    }
}
