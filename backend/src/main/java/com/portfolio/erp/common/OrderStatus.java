package com.portfolio.erp.common;

import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;

/** 발주·수주 공통 상태 기계 (02-process §3, §4). */
public enum OrderStatus {
    DRAFT, CONFIRMED, PARTIAL, COMPLETED, CLOSED, CANCELLED;

    public enum Action { UPDATE, CONFIRM, CANCEL, CLOSE, PROCESS }

    /** CANCEL의 "처리 0건 CONFIRMED" 조건은 CONFIRMED 자체가 보장 (처리 1건 이상이면 PARTIAL/COMPLETED). */
    public boolean allows(Action action) {
        return switch (action) {
            case UPDATE, CONFIRM -> this == DRAFT;
            case CANCEL -> this == DRAFT || this == CONFIRMED;
            case CLOSE -> this == PARTIAL;
            case PROCESS -> this == CONFIRMED || this == PARTIAL;
        };
    }

    public void require(Action action) {
        if (!allows(action)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "%s 상태에서는 %s 할 수 없습니다.".formatted(this, action));
        }
    }

    /** 확정·취소·마감 결과 상태. PROCESS 결과는 잔량으로 결정되므로 afterProcessing 사용. */
    public OrderStatus next(Action action) {
        require(action);
        return switch (action) {
            case CONFIRM -> CONFIRMED;
            case CANCEL -> CANCELLED;
            case CLOSE -> CLOSED;
            case UPDATE, PROCESS -> this;
        };
    }

    public static OrderStatus afterProcessing(boolean allLinesDone) {
        return allLinesDone ? COMPLETED : PARTIAL;
    }
}
