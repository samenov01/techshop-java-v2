package kz.techshop.common;

import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * A rule of the shop was violated. The code (for example "stock" or "invalidCoupon") is the same
 * key the client uses to show a translated message in Russian, Kazakh or English.
 */
public class BusinessException extends RuntimeException {

    private static final Set<String> NOT_FOUND = Set.of(
            "unavailable", "orderMissing", "returnMissing", "ticketMissing", "customerMissing",
            "reviewMissing", "notificationMissing", "productMissing");
    private static final Set<String> CONFLICT = Set.of(
            "stock", "quoteChanged", "duplicateOperation", "emailTaken", "codeTaken", "skuTaken",
            "productExists", "reviewExists", "compensationExists", "orderClosed", "returnClosed",
            "sessionActive", "ticketClosed");

    private final String code;

    public BusinessException(String code) {
        super(code);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus status() {
        if ("loginRequired".equals(code) || "invalidLogin".equals(code)) return HttpStatus.UNAUTHORIZED;
        if ("adminOnly".equals(code) || "customerOnly".equals(code)) return HttpStatus.FORBIDDEN;
        if (NOT_FOUND.contains(code)) return HttpStatus.NOT_FOUND;
        if (CONFLICT.contains(code)) return HttpStatus.CONFLICT;
        return HttpStatus.BAD_REQUEST;
    }

    /** Throws when the condition does not hold, like need() in the original TypeScript code. */
    public static void need(boolean condition, String code) {
        if (!condition) throw new BusinessException(code);
    }
}
