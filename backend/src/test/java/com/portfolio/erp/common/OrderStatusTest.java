package com.portfolio.erp.common;

import com.portfolio.erp.common.OrderStatus.Action;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** 02-process §3 상태 전이 표 전체 (순수 로직 단위 테스트). */
class OrderStatusTest {

    @ParameterizedTest(name = "{0}: UPDATE={1} CONFIRM={2} CANCEL={3} CLOSE={4} PROCESS={5}")
    @CsvSource({
            "DRAFT,     true,  true,  true,  false, false",
            "CONFIRMED, false, false, true,  false, true",
            "PARTIAL,   false, false, false, true,  true",
            "COMPLETED, false, false, false, false, false",
            "CLOSED,    false, false, false, false, false",
            "CANCELLED, false, false, false, false, false",
    })
    void transitionTable(OrderStatus s, boolean update, boolean confirm, boolean cancel, boolean close, boolean process) {
        assertThat(s.allows(Action.UPDATE)).isEqualTo(update);
        assertThat(s.allows(Action.CONFIRM)).isEqualTo(confirm);
        assertThat(s.allows(Action.CANCEL)).isEqualTo(cancel);
        assertThat(s.allows(Action.CLOSE)).isEqualTo(close);
        assertThat(s.allows(Action.PROCESS)).isEqualTo(process);
    }

    @ParameterizedTest
    @CsvSource({"DRAFT, CONFIRM, CONFIRMED", "DRAFT, CANCEL, CANCELLED", "CONFIRMED, CANCEL, CANCELLED", "PARTIAL, CLOSE, CLOSED"})
    void nextStatus(OrderStatus from, Action action, OrderStatus to) {
        assertThat(from.next(action)).isEqualTo(to);
    }

    @ParameterizedTest
    @CsvSource({"true, COMPLETED", "false, PARTIAL"})
    void afterProcessing(boolean allDone, OrderStatus expected) {
        assertThat(OrderStatus.afterProcessing(allDone)).isEqualTo(expected);
    }
}
