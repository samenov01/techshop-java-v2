package kz.techshop.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Shop-wide constants. Offer dates are calendar days in Kazakhstan time. */
public final class Shop {
    public static final ZoneId ZONE = ZoneId.of("Asia/Almaty");
    public static final long LOCAL_DELIVERY_FEE = 120_000;
    public static final long REGIONAL_DELIVERY_FEE = 190_000;

    private Shop() {
    }

    public static LocalDate day(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }
}
