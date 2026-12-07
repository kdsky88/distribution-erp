package com.portfolio.erp.partner;

public enum PartnerType {
    SUPPLIER, CUSTOMER, BOTH;

    public boolean canSupply() {
        return this == SUPPLIER || this == BOTH;
    }

    public boolean canBuy() {
        return this == CUSTOMER || this == BOTH;
    }
}
