package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Which goods a coupon discounts. */
public enum ItemScope {
    ALL, CATEGORY, PRODUCT, BRAND;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
