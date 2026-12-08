package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Shop;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Sales analytics computed from the database only (no sample figures). Definitions, in tiyn:
 * revenue = goods − coupon discount of delivered orders, minus refunds; money received = revenue −
 * bonuses redeemed + delivery fees; COGS = purchase price frozen in each order line × quantity;
 * gross profit = revenue of costed lines − COGS; reserve = bonuses accrued in the period.
 */
@Service
public class FinanceService {
    private static final Set<String> ACCRUED = Set.of("purchaseBonus", "campaignBonus", "reviewReward", "compensation");

    private final OrderRepository orders;
    private final ReturnRequestRepository returns;
    private final BonusEntryRepository bonusEntries;
    private final CompensationRepository compensations;
    private final ProductRepository products;
    private final ReviewRepository reviews;
    private final ReviewReplyRepository replies;
    private final TicketRepository tickets;
    private final OfferRepository offers;
    private final OfferUseRepository offerUses;
    private final UserRepository users;
    private final LoyaltyService loyalty;
    private final Clock clock;

    public FinanceService(OrderRepository orders, ReturnRequestRepository returns, BonusEntryRepository bonusEntries,
                          CompensationRepository compensations, ProductRepository products, ReviewRepository reviews,
                          ReviewReplyRepository replies, TicketRepository tickets, OfferRepository offers, OfferUseRepository offerUses,
                          UserRepository users, LoyaltyService loyalty, Clock clock) {
        this.orders = orders;
        this.returns = returns;
        this.bonusEntries = bonusEntries;
        this.compensations = compensations;
        this.products = products;
        this.reviews = reviews;
        this.replies = replies;
        this.tickets = tickets;
        this.offers = offers;
        this.offerUses = offerUses;
        this.users = users;
        this.loyalty = loyalty;
        this.clock = clock;
    }

    /** [from, to) in UTC instants; null means unbounded. */
    public record Period(Instant from, Instant to) {
        boolean contains(Instant at) {
            return at != null && (from == null || !at.isBefore(from)) && (to == null || at.isBefore(to));
        }
    }

    /** today, week, month30, thisMonth, all or custom (from/to are local dates, inclusive). */
    public Period period(String kind, LocalDate from, LocalDate to) {
        LocalDate today = Shop.day(clock.instant());
        Instant tomorrow = start(today.plusDays(1));
        return switch (kind == null ? "month30" : kind) {
            case "today" -> new Period(start(today), tomorrow);
            case "week" -> new Period(start(today.minusDays(6)), tomorrow);
            case "month30" -> new Period(start(today.minusDays(29)), tomorrow);
            case "thisMonth" -> new Period(start(today.withDayOfMonth(1)), tomorrow);
            case "custom" -> {
                if (from == null || to == null || from.isAfter(to)) throw new BusinessException("invalidPeriod");
                yield new Period(start(from), start(to.plusDays(1)));
            }
            default -> new Period(null, null);
        };
    }

    private static Instant start(LocalDate day) {
        return day.atStartOfDay(Shop.ZONE).toInstant();
    }

    private static Instant deliveredAt(Order o) {
        return o.getHistory().stream().filter(h -> h.getStage() == Stage.DELIVERED).map(OrderStatusEntry::getCreatedAt).findFirst().orElse(null);
    }

    public record ProductMoney(Long id, String name, String category, long units, long revenue, Long cogs, Long gross) {
    }

    public record Money(long orders, long revenue, long moneyReceived, long cogs, long grossProfit, Double margin, double coverage,
                        long uncostedLines, long couponDiscounts, long autoDiscounts, long bonusPaid, long bonusAccrued,
                        long bonusRedeemed, long reserve, long resultAfterReserve, long fees, long refunds, long refundMoney,
                        long compensations, long compensationBonus, long averageCheck, long units, long stockValue,
                        long defectiveValue, long uncostedProducts, List<ProductMoney> products) {
    }

    private static final class Acc {
        String name;
        String category;
        long units, revenue, cogs;
        boolean costed = true;
    }

    @Transactional(readOnly = true)
    public Money finance(Period period) {
        Map<Long, String> categoryOf = new HashMap<>();
        List<Product> catalog = products.findAll();
        catalog.forEach(p -> categoryOf.put(p.getId(), p.categoryCode()));
        List<Order> delivered = orders.findAll().stream()
                .filter(o -> o.getStatus() == OrderStatus.COMPLETED && period.contains(deliveredAt(o))).toList();
        long revenue = 0, revenueCosted = 0, cogs = 0, coupons = 0, auto = 0, bonusPaid = 0, fees = 0, units = 0, uncosted = 0;
        Map<Long, Acc> per = new LinkedHashMap<>();
        for (Order o : delivered) {
            revenue += o.getGoods() - o.getCouponDiscount();
            coupons += o.getCouponDiscount();
            bonusPaid += o.getSpent();
            fees += o.getFee();
            auto += o.getAutoDiscount();
            for (OrderLine l : o.getLines()) {
                long lineRevenue = l.amount() - l.getCouponShare();
                units += l.getQuantity();
                Acc a = per.computeIfAbsent(l.getProductId(), k -> new Acc());
                a.name = l.getName();
                a.category = categoryOf.get(l.getProductId());
                a.units += l.getQuantity();
                a.revenue += lineRevenue;
                if (l.getUnitCost() == null) {
                    uncosted++;
                    a.costed = false;
                } else {
                    revenueCosted += lineRevenue;
                    cogs += l.getUnitCost() * l.getQuantity();
                    a.cogs += l.getUnitCost() * l.getQuantity();
                }
            }
        }
        // Refunds completed in the period reduce revenue; a unit received fit for sale also returns its cost.
        long refundMoney = 0;
        List<ReturnRequest> refunds = returns.findAll().stream()
                .filter(r -> r.getStatus() == ReturnStatus.REFUNDED && period.contains(r.getUpdatedAt())).toList();
        for (ReturnRequest r : refunds) {
            long rev = r.getRefundRevenue() == null ? 0 : r.getRefundRevenue();
            revenue -= rev;
            refundMoney += r.getRefundMoney() == null ? 0 : r.getRefundMoney();
            bonusPaid -= r.getRefundBonus() == null ? 0 : r.getRefundBonus();
            units -= r.getQuantity();
            Long unitCost = r.getOrder().getLines().stream().filter(l -> l.getProductId().equals(r.getProductId()))
                    .map(OrderLine::getUnitCost).filter(Objects::nonNull).findFirst().orElse(null);
            boolean sellable = r.getItemCondition() == ItemCondition.SELLABLE;
            if (unitCost != null) {
                revenueCosted -= rev;
                if (sellable) cogs -= unitCost * r.getQuantity();
            }
            Acc a = per.get(r.getProductId());
            if (a != null) {
                a.units -= r.getQuantity();
                a.revenue -= rev;
                if (unitCost != null && sellable) a.cogs -= unitCost * r.getQuantity();
            }
        }
        List<BonusEntry> ledger = bonusEntries.findAll().stream().filter(b -> period.contains(b.getCreatedAt())).toList();
        long accrued = ledger.stream().filter(b -> ACCRUED.contains(b.getReason())).mapToLong(BonusEntry::getAmount).sum();
        long redeemed = -ledger.stream().filter(b -> "spentBonus".equals(b.getReason()) || "returnedBonus".equals(b.getReason()))
                .mapToLong(BonusEntry::getAmount).sum();
        long reversals = ledger.stream().filter(b -> "returnReversal".equals(b.getReason())).mapToLong(BonusEntry::getAmount).sum();
        List<Compensation> comps = compensations.findAll().stream()
                .filter(c -> "GRANTED".equals(c.getStatus()) && period.contains(c.getCreatedAt())).toList();
        long grossProfit = revenueCosted - cogs;
        long reserve = accrued + reversals;
        long count = delivered.size();
        List<ProductMoney> productMoney = per.entrySet().stream().map(e -> {
                    Acc a = e.getValue();
                    return new ProductMoney(e.getKey(), a.name, a.category, a.units, a.revenue, a.costed ? a.cogs : null,
                            a.costed ? a.revenue - a.cogs : null);
                })
                .sorted(Comparator.comparing((ProductMoney p) -> p.gross() == null ? Long.MIN_VALUE : p.gross()).reversed()
                        .thenComparing(Comparator.comparingLong(ProductMoney::revenue).reversed()))
                .toList();
        return new Money(count, revenue, revenue - bonusPaid + fees, cogs, grossProfit,
                revenueCosted > 0 ? (double) grossProfit / revenueCosted : null,
                revenue > 0 ? Math.max(0, Math.min(1, (double) revenueCosted / revenue)) : 1, uncosted, coupons, auto, bonusPaid,
                accrued, redeemed, reserve, grossProfit - reserve, fees, refunds.size(), refundMoney, comps.size(),
                comps.stream().filter(c -> c.getKind() == CompensationKind.BONUS).mapToLong(Compensation::getAmount).sum(),
                count == 0 ? 0 : Math.round((double) revenue / count), units,
                catalog.stream().mapToLong(p -> (p.getCost() == null ? 0 : p.getCost()) * p.getStock()).sum(),
                catalog.stream().mapToLong(p -> (p.getCost() == null ? 0 : p.getCost()) * p.getDefective()).sum(),
                catalog.stream().filter(p -> p.getCost() == null && p.getStock() > 0).count(), productMoney);
    }

    public record Point(String key, long orders, long revenue, long gross) {
    }

    public record StockRow(Long id, String name, int stock, int minStock) {
    }

    public record Tier(String code, String nameRu, String nameKk, String nameEn, long count) {
    }

    public record CategoryMoney(String key, long units, long revenue) {
    }

    public record Dashboard(Money money, long customers, long newCustomers, long orders, Map<String, Long> statuses, List<Point> series,
                            boolean monthly, List<CategoryMoney> categories, List<ProductMoney> top, List<StockRow> lowStock,
                            List<StockRow> outOfStock, Double rating, long reviewCount, List<Long> ratingSpread, long negative,
                            long unanswered, long freshTickets, long openTickets, long returns, long promoUses, List<Tier> tiers) {
    }

    /** Everything the admin dashboard draws with Chart.js: series, statuses, categories, top products. */
    @Transactional(readOnly = true)
    public Dashboard dashboard(Period period) {
        Money money = finance(period);
        List<Order> all = orders.findAll();
        List<Order> inPeriod = all.stream().filter(o -> period.contains(o.getCreatedAt())).toList();
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (String k : List.of("new", "processing", "completed", "cancelled")) statuses.put(k, 0L);
        for (Order o : inPeriod) {
            String key = o.getStatus() == OrderStatus.CANCELLED ? "cancelled" : o.getStatus() == OrderStatus.COMPLETED ? "completed"
                    : o.getStage() == Stage.CREATED ? "new" : "processing";
            statuses.merge(key, 1L, Long::sum);
        }

        Instant now = clock.instant();
        LocalDate first = period.from() != null ? Shop.day(period.from())
                : inPeriod.stream().map(o -> Shop.day(o.getCreatedAt())).min(Comparator.naturalOrder()).orElse(Shop.day(now));
        LocalDate last = period.to() != null ? Shop.day(period.to().minusMillis(1)) : Shop.day(now);
        boolean monthly = period.from() == null || Duration.between(first.atStartOfDay(), last.atStartOfDay()).toDays() > 62;
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(monthly ? "yyyy-MM" : "yyyy-MM-dd");
        Map<String, long[]> series = new LinkedHashMap<>();
        for (LocalDate d = monthly ? first.withDayOfMonth(1) : first; !d.isAfter(last) && series.size() <= 400;
             d = monthly ? d.plusMonths(1) : d.plusDays(1)) {
            series.put(d.format(fmt), new long[3]);
        }
        for (Order o : inPeriod) {
            if (o.getStatus() == OrderStatus.CANCELLED) continue;
            long[] p = series.get(Shop.day(o.getCreatedAt()).format(fmt));
            if (p != null) p[0]++;
        }
        for (Order o : all) {
            Instant at = deliveredAt(o);
            if (o.getStatus() != OrderStatus.COMPLETED || !period.contains(at)) continue;
            long[] p = series.get(Shop.day(at).format(fmt));
            if (p == null) continue;
            p[1] += o.getGoods() - o.getCouponDiscount();
            p[2] += o.getLines().stream().filter(l -> l.getUnitCost() != null)
                    .mapToLong(l -> l.amount() - l.getCouponShare() - l.getUnitCost() * l.getQuantity()).sum();
        }
        for (ReturnRequest r : returns.findAll()) {
            if (r.getStatus() != ReturnStatus.REFUNDED || !period.contains(r.getUpdatedAt())) continue;
            long[] p = series.get(Shop.day(r.getUpdatedAt()).format(fmt));
            if (p == null) continue;
            long rev = r.getRefundRevenue() == null ? 0 : r.getRefundRevenue();
            p[1] -= rev;
            Long cost = r.getOrder().getLines().stream().filter(l -> l.getProductId().equals(r.getProductId()))
                    .map(OrderLine::getUnitCost).filter(Objects::nonNull).findFirst().orElse(null);
            if (cost != null) p[2] -= rev - (r.getItemCondition() == ItemCondition.SELLABLE ? cost * r.getQuantity() : 0);
        }

        Map<String, long[]> cats = new LinkedHashMap<>();
        for (ProductMoney p : money.products()) {
            long[] c = cats.computeIfAbsent(p.category() == null ? "other" : p.category(), k -> new long[2]);
            c[0] += p.units();
            c[1] += p.revenue();
        }
        List<Review> allReviews = reviews.findAll();
        List<Review> periodReviews = allReviews.stream().filter(r -> period.contains(r.getCreatedAt())).toList();
        List<Product> active = products.findByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .sorted(Comparator.comparingInt(Product::getStock)).toList();
        List<Ticket> allTickets = tickets.findAll();
        Set<Long> codedOffers = new HashSet<>();
        offers.findAll().stream().filter(o -> o.getCode() != null).forEach(o -> codedOffers.add(o.getId()));
        Map<Long, Order> byId = new HashMap<>();
        all.forEach(o -> byId.put(o.getId(), o));
        long promoUses = offerUses.findAll().stream().filter(u -> codedOffers.contains(u.getOfferId())).map(u -> byId.get(u.getOrderId()))
                .filter(o -> o != null && o.getStatus() != OrderStatus.CANCELLED && period.contains(o.getCreatedAt())).count();
        List<User> customers = users.findByRole(Role.CUSTOMER);
        Map<String, Long> tierCounts = new HashMap<>();
        for (User c : customers) {
            LoyaltyLevel level = loyalty.status(c.getId()).level();
            tierCounts.merge(level == null ? "" : level.getCode(), 1L, Long::sum);
        }
        return new Dashboard(money, customers.size(), customers.stream().filter(c -> period.contains(c.getCreatedAt())).count(),
                inPeriod.size(), statuses,
                series.entrySet().stream().map(e -> new Point(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2])).toList(),
                monthly,
                cats.entrySet().stream().map(e -> new CategoryMoney(e.getKey(), e.getValue()[0], e.getValue()[1]))
                        .sorted(Comparator.comparingLong(CategoryMoney::revenue).reversed()).toList(),
                money.products().stream().sorted(Comparator.comparingLong(ProductMoney::units).reversed()).limit(5).toList(),
                active.stream().filter(p -> p.getStock() > 0 && p.getStock() <= p.getMinStock())
                        .map(p -> new StockRow(p.getId(), p.getName(), p.getStock(), p.getMinStock())).toList(),
                active.stream().filter(p -> p.getStock() == 0).map(p -> new StockRow(p.getId(), p.getName(), 0, p.getMinStock())).toList(),
                allReviews.isEmpty() ? null : allReviews.stream().mapToInt(Review::getRating).average().orElse(0), allReviews.size(),
                List.of(1, 2, 3, 4, 5).stream().map(s -> periodReviews.stream().filter(r -> r.getRating() == s).count()).toList(),
                periodReviews.stream().filter(r -> r.getRating() <= 2).count(),
                allReviews.stream().filter(r -> !replies.existsById(r.getId())).count(),
                allTickets.stream().filter(t -> t.getStatus() == TicketStatus.NEW).count(),
                allTickets.stream().filter(t -> t.getStatus() != TicketStatus.RESOLVED && t.getStatus() != TicketStatus.CLOSED).count(),
                returns.findAll().stream().filter(r -> period.contains(r.getCreatedAt())).count(), promoUses,
                loyalty.levels().stream().map(l -> new Tier(l.getCode(), l.getNameRu(), l.getNameKk(), l.getNameEn(),
                        tierCounts.getOrDefault(l.getCode(), 0L))).toList());
    }
}
