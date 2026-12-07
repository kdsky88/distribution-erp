package com.portfolio.erp.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDto {
    private OrderDto() {}

    public record Request(@NotNull Long partnerId, @NotNull LocalDate orderDate,
                          @NotEmpty List<@Valid @NotNull LineRequest> lines) {}

    public record LineRequest(@NotNull Long itemId, @NotNull @Positive Integer quantity,
                              @NotNull @PositiveOrZero Long unitPrice) {}

    public record Response(Long id, String orderNo, Long partnerId, String partnerName, LocalDate orderDate,
                           SalesOrder.Status status, long totalAmount, List<LineResponse> lines, LocalDateTime createdAt) {
        public static Response from(SalesOrder o) {
            return new Response(o.getId(), o.getOrderNo(), o.getPartner().getId(), o.getPartner().getName(),
                    o.getOrderDate(), o.getStatus(), o.getTotalAmount(),
                    o.getLines().stream().map(LineResponse::from).toList(), o.getCreatedAt());
        }
    }

    public record LineResponse(Long id, Long itemId, String itemName, int quantity, long unitPrice, long amount) {
        static LineResponse from(OrderLine l) {
            return new LineResponse(l.getId(), l.getItem().getId(), l.getItem().getName(),
                    l.getQuantity(), l.getUnitPrice(), l.getAmount());
        }
    }
}
