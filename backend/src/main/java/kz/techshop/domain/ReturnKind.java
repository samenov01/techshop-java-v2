package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** A refund or a replacement of a delivered item. */
public enum ReturnKind {
    REFUND, REPLACEMENT;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
