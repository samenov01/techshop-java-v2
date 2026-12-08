package kz.techshop;

import kz.techshop.common.Money;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Integer money arithmetic: no floating-point drift, and split parts add up to the whole. */
class MoneyTest {
    @Test
    void percentIsRoundedToWholeTiyn() {
        assertThat(Money.percent(14_298_000, 10)).isEqualTo(1_429_800);
        assertThat(Money.percent(199, 3)).isEqualTo(6);
        assertThat(Money.percent(Long.MAX_VALUE / 200, 100)).isPositive();
    }

    @Test
    void cumulativeSharesNeverLoseATiyn() {
        long total = 1_000, whole = 3;
        long sum = 0;
        for (int i = 0; i < whole; i++) sum += Money.cumulative(total, i + 1, whole) - Money.cumulative(total, i, whole);
        assertThat(sum).isEqualTo(total);
    }
}
