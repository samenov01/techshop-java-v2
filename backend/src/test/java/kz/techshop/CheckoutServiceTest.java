package kz.techshop;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.OrderRepository;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.service.BonusService;
import kz.techshop.service.PricingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.*;

/** Business rules of checkout: totals, discounts, stock checks and cancellation. */
@SpringBootTest
class CheckoutServiceTest extends TestSupport {
    @Autowired OrderRepository orderRepository;
    @Autowired BonusService bonus;

    /** Defence example: a discount condition and the resulting order total. */
    @Test
    void couponDiscountIsAppliedToTheOrderTotal() {
        AuthUser user = newCustomer();
        setStock(8, 10); // HyperX Cloud III, no automatic campaign
        Owner owner = Owner.ofUser(user);
        cart.setQuantity(owner, 8L, 2);
        long unit = products.findById(8L).orElseThrow().discountedPrice();

        PricingService.Quote q = orders.quote(owner, pickup("WELCOME10"));

        assertThat(q.goods()).isEqualTo(unit * 2);
        assertThat(q.discount()).isEqualTo(Math.round(unit * 2 * 0.10));
        assertThat(q.fee()).isZero(); // pickup is free
        assertThat(q.total()).isEqualTo(q.goods() - q.discount());
        assertThat(q.lines()).singleElement().satisfies(l -> assertThat(l.couponShare()).isEqualTo(q.discount()));
    }

    @Test
    void courierDeliveryFeeDependsOnTheCity() {
        AuthUser user = newCustomer();
        setStock(8, 10);
        Owner owner = Owner.ofUser(user);
        cart.setQuantity(owner, 8L, 1);
        var almaty = orders.quote(owner, new PricingService.Checkout("", 0, "Алматы", DeliveryMethod.COURIER, null, Tender.CARD_DEMO));
        var aktau = orders.quote(owner, new PricingService.Checkout("", 0, "Актау", DeliveryMethod.COURIER, null, Tender.CARD_DEMO));
        assertThat(almaty.fee()).isEqualTo(120_000);
        assertThat(aktau.fee()).isEqualTo(190_000);
        assertThat(aktau.total() - almaty.total()).isEqualTo(70_000);
    }

    @Test
    void unknownCouponIsRejected() {
        AuthUser user = newCustomer();
        setStock(8, 10);
        cart.setQuantity(Owner.ofUser(user), 8L, 1);
        assertThatThrownBy(() -> orders.quote(Owner.ofUser(user), pickup("NOSUCHCODE")))
                .isInstanceOf(BusinessException.class).hasMessage("invalidCoupon");
    }

    @Test
    void orderReducesStockAndWritesTheJournal() {
        AuthUser user = newCustomer();
        setStock(7, 5);
        Long id = buy(user, 7, 2, "");
        assertThat(stock(7)).isEqualTo(3);
        Order order = orderRepository.findById(id).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(order.getPayment()).isEqualTo(Payment.PAID);
        assertThat(cart.lines(Owner.userKey(user.id()))).isEmpty();
    }

    @Test
    void cartCannotHoldMoreThanTheStock() {
        AuthUser user = newCustomer();
        setStock(6, 2);
        assertThatThrownBy(() -> cart.setQuantity(Owner.ofUser(user), 6L, 3))
                .isInstanceOf(BusinessException.class).hasMessage("stock");
    }

    /** Stock is checked again at checkout: someone else may have bought the goods meanwhile. */
    @Test
    void checkoutFailsWhenStockRanOutAfterAddingToCart() {
        AuthUser user = newCustomer();
        setStock(6, 2);
        cart.setQuantity(Owner.ofUser(user), 6L, 2);
        String signature = orders.quote(Owner.ofUser(user), pickup("")).signature();
        setStock(6, 1);
        assertThatThrownBy(() -> orders.placeOrder(user, pickup(""), signature))
                .isInstanceOf(BusinessException.class).hasMessage("stock");
        assertThat(stock(6)).isEqualTo(1);
    }

    @Test
    void changedPriceRequiresANewConfirmation() {
        AuthUser user = newCustomer();
        setStock(5, 5);
        cart.setQuantity(Owner.ofUser(user), 5L, 1);
        String signature = orders.quote(Owner.ofUser(user), pickup("")).signature();
        assertThatThrownBy(() -> orders.placeOrder(user, pickup(""), signature + "x"))
                .isInstanceOf(BusinessException.class).hasMessage("quoteChanged");
    }

    @Test
    void cancellationRestoresStockAndMarksPaymentRefunded() {
        AuthUser user = newCustomer();
        setStock(4, 4);
        Long id = buy(user, 4, 3, "");
        assertThat(stock(4)).isEqualTo(1);
        orders.cancel(user, id, Stage.CREATED);
        Order order = orderRepository.findById(id).orElseThrow();
        assertThat(stock(4)).isEqualTo(4);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getPayment()).isEqualTo(Payment.REFUNDED);
        assertThatThrownBy(() -> orders.advance(admin(), id, null)).hasMessage("orderClosed");
    }

    @Test
    void deliveryCreditsPurchaseBonuses() {
        AuthUser user = newCustomer();
        setStock(3, 5);
        Long id = buy(user, 3, 1, "");
        long earn = orderRepository.findById(id).orElseThrow().getEarn();
        assertThat(earn).isPositive();
        for (int i = 0; i < 3; i++) orders.advance(admin(), id, null); // pickup: confirmed, packing, delivered
        assertThat(orderRepository.findById(id).orElseThrow().getStage()).isEqualTo(Stage.DELIVERED);
        assertThat(bonus.balance(user.id())).isEqualTo(earn);
    }

    @Test
    void customerCannotSeeAnotherCustomersOrder() {
        AuthUser owner = newCustomer();
        AuthUser stranger = newCustomer();
        setStock(3, 5);
        Long id = buy(owner, 3, 1, "");
        assertThatThrownBy(() -> orders.one(stranger, id)).hasMessage("orderMissing");
        assertThatThrownBy(() -> orders.cancel(stranger, id, null)).hasMessage("orderMissing");
    }
}
