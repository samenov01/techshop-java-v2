package kz.techshop.config;

import jakarta.persistence.EntityManager;
import kz.techshop.domain.*;
import kz.techshop.repository.OrderRepository;
import kz.techshop.repository.UserRepository;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Creates the administrator account on first start and, when techshop.demo-data=true, demo
 * customers with orders. Demo orders go through the real services (cart → quote → checkout →
 * fulfilment), so stock, bonuses and statistics are consistent. Demo passwords are not real.
 */
@Component
public class DemoDataLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final UserRepository users;
    private final OrderRepository orders;
    private final AccountService accounts;
    private final CartService cart;
    private final OrderService orderService;
    private final SupportService support;
    private final ReviewAdminService reviews;
    private final TransactionTemplate tx;
    private final EntityManager em;
    private final boolean demo;
    private final String adminPassword;

    public DemoDataLoader(UserRepository users, OrderRepository orders, AccountService accounts, CartService cart, OrderService orderService,
                          SupportService support, ReviewAdminService reviews, TransactionTemplate tx, EntityManager em,
                          @Value("${techshop.demo-data:true}") boolean demo,
                          @Value("${techshop.admin-password:Admin12345}") String adminPassword) {
        this.users = users;
        this.orders = orders;
        this.accounts = accounts;
        this.cart = cart;
        this.orderService = orderService;
        this.support = support;
        this.reviews = reviews;
        this.tx = tx;
        this.em = em;
        this.demo = demo;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!users.existsByRole(Role.ADMIN)) {
            accounts.create("TechShop", AccountService.ADMIN_EMAIL, "", adminPassword, Role.ADMIN);
            log.info("Administrator account created: {}", AccountService.ADMIN_EMAIL);
        }
        if (!demo || users.findByEmail("demo@techshop.local").isPresent()) return;
        AuthUser admin = AuthUser.of(users.findByEmail(AccountService.ADMIN_EMAIL).orElseThrow());
        AuthUser aigerim = customer("Айгерим Демо", "demo@techshop.local", "+7 701 000 00 01", "Demo12345", "Алматы", "Абая", "10");
        AuthUser timur = customer("Тимур Демо", "timur@techshop.local", "+7 702 000 00 02", "Demo12345", "Астана", "Кабанбай батыра", "5");

        Long first = order(aigerim, List.of(new long[]{1, 1}, new long[]{3, 1}), DeliveryMethod.COURIER, "Алматы", Tender.CARD_DEMO, "");
        deliver(admin, first);
        Long second = order(timur, List.of(new long[]{2, 1}), DeliveryMethod.PICKUP, "Астана", Tender.CASH, "WELCOME10");
        deliver(admin, second);
        Long third = order(aigerim, List.of(new long[]{5, 2}), DeliveryMethod.COURIER, "Алматы", Tender.CARD_DEMO, "");
        orderService.advance(admin, third, null);
        order(timur, List.of(new long[]{8, 1}), DeliveryMethod.COURIER, "Астана", Tender.CASH, "");

        orderService.review(aigerim, first, 1L, 5, "Очень лёгкая мышь, сенсор отличный. Доставили за два дня.");
        orderService.review(timur, second, 2L, 4, "Хорошее качество, но хотелось бы больше цветов.");
        Long ticket = support.open(aigerim, "Подскажите, можно ли изменить адрес доставки для заказа?", third, TicketTopic.DELIVERY);
        support.send(admin, ticket, "Здравствуйте! Да, напишите новый адрес, и мы передадим его курьеру.");
        reviews.saveReply(admin, firstReview(), "Спасибо за отзыв! Рады, что покупка понравилась.");
        spreadDates(List.of(first, second, third));
        log.info("Demo data created: demo@techshop.local / Demo12345, timur@techshop.local / Demo12345");
    }

    private Long firstReview() {
        return em.createQuery("select min(r.id) from Review r", Long.class).getSingleResult();
    }

    private AuthUser customer(String name, String email, String phone, String password, String city, String street, String house) {
        User u = accounts.create(name, email, phone, password, Role.CUSTOMER);
        accounts.saveAddress(u.getId(), new AccountService.AddressFields(city, street, house, "12", "1", "3", ""), null);
        return AuthUser.of(u);
    }

    private Long order(AuthUser user, List<long[]> items, DeliveryMethod method, String city, Tender tender, String code) {
        Owner owner = Owner.ofUser(user);
        for (long[] item : items) cart.setQuantity(owner, item[0], (int) item[1]);
        Long address = method == DeliveryMethod.COURIER ? accounts.addresses(user.id()).getFirst().getId() : null;
        var checkout = new PricingService.Checkout(code, 0, city, method, address, tender);
        var quote = orderService.quote(owner, checkout);
        return orderService.placeOrder(user, checkout, quote.signature());
    }

    private void deliver(AuthUser admin, Long id) {
        for (int i = 0; i < 6; i++) {
            if (orders.findById(id).orElseThrow().getStage() == Stage.DELIVERED) return;
            orderService.advance(admin, id, null);
        }
    }

    /** Moves demo history into the past so the dashboard charts have several days of data. */
    private void spreadDates(List<Long> ids) {
        tx.executeWithoutResult(s -> {
            int days = 12;
            for (Long id : ids) {
                Order o = orders.findById(id).orElseThrow();
                Duration shift = Duration.ofDays(days);
                o.setCreatedAt(o.getCreatedAt().minus(shift));
                o.setEta(o.getEta().minus(shift));
                int step = 0;
                for (OrderStatusEntry h : o.getHistory()) h.setCreatedAt(o.getCreatedAt().plus(Duration.ofHours(6L * step++)));
                Instant delivered = o.getCreatedAt().plus(Duration.ofHours(6L * Math.max(0, step - 1)));
                em.createQuery("update BonusEntry b set b.createdAt = :t where b.orderId = :o").setParameter("t", delivered).setParameter("o", id).executeUpdate();
                em.createQuery("update Review r set r.createdAt = :t where r.orderId = :o").setParameter("t", delivered.plus(Duration.ofDays(1)))
                        .setParameter("o", id).executeUpdate();
                days -= 4;
            }
        });
    }
}
