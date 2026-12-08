package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Topic of a support conversation. */
public enum TicketTopic {
    PRODUCT, DELIVERY, PAYMENT, BONUSES, COUPONS, RETURN, WARRANTY, OTHER;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
