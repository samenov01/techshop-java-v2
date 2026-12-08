package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Lifecycle of a return request. */
public enum ReturnStatus {
    CREATED, REVIEWING, APPROVED, REJECTED, AWAITING_ITEM, RECEIVED, REFUNDED, REPLACED;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
