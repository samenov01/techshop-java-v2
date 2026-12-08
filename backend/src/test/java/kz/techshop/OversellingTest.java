package kz.techshop;

import kz.techshop.common.BusinessException;
import kz.techshop.repository.StockMovementRepository;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.service.PricingService;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The hard task of the project: several shoppers check out the last units at the same moment.
 * Row locks (SELECT ... FOR UPDATE) serialise the checkouts, so stock never goes below zero.
 */
@SpringBootTest
class OversellingTest extends TestSupport {
    @Autowired StockMovementRepository movements;

    @RepeatedTest(3)
    void concurrentCheckoutsNeverSellMoreThanTheStock() throws Exception {
        final long product = 2;
        final int buyers = 6;
        setStock(product, 2);
        List<AuthUser> users = new ArrayList<>();
        List<String> signatures = new ArrayList<>();
        PricingService.Checkout checkout = pickup("");
        for (int i = 0; i < buyers; i++) {
            AuthUser u = newCustomer();
            cart.setQuantity(Owner.ofUser(u), product, 1);
            users.add(u);
            signatures.add(orders.quote(Owner.ofUser(u), checkout).signature());
        }

        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger sold = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            int n = i;
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    orders.placeOrder(users.get(n), checkout, signatures.get(n));
                    sold.incrementAndGet();
                } catch (BusinessException e) {
                    assertThat(e.getCode()).isEqualTo("stock");
                    refused.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(sold.get()).isEqualTo(2);
        assertThat(refused.get()).isEqualTo(buyers - 2);
        assertThat(stock(product)).isZero();
    }
}
