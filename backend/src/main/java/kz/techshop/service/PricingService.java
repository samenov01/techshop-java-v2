package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Cities;
import kz.techshop.common.Money;
import kz.techshop.common.Shop;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

import static kz.techshop.common.BusinessException.need;

/**
 * Prices, campaigns, coupons and bonus spending. quote() computes the whole order on the server:
 * the client never sends prices or totals, it only shows what the server calculated.
 */
@Service
public class PricingService {
    private static final Pattern CAMPAIGN_CODE = Pattern.compile("^[A-Z0-9_-]{2,30}$");
    private static final Pattern PERSONAL_CODE = Pattern.compile("^[A-Z0-9_-]{3,30}$");
    private static final long MAX = 1_000_000_000L;

    private final OfferRepository offers;
    private final OfferUseRepository uses;
    private final OrderRepository orders;
    private final UserRepository users;
    private final CampaignSeenRepository seen;
    private final BonusService bonus;
    private final LoyaltyService loyalty;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public PricingService(OfferRepository offers, OfferUseRepository uses, OrderRepository orders, UserRepository users,
                          CampaignSeenRepository seen, BonusService bonus, LoyaltyService loyalty, SettingsService settings,
                          NotificationService notifications, AuditService audit, Clock clock) {
        this.offers = offers;
        this.uses = uses;
        this.orders = orders;
        this.users = users;
        this.seen = seen;
        this.bonus = bonus;
        this.loyalty = loyalty;
        this.settings = settings;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- context

    /** Everything needed to price goods for one shopper at one moment. */
    public record Context(List<Offer> offers, Map<Long, Long> uses, AuthUser user, boolean first, Instant now) {
        public long usesOf(Offer o) {
            return uses.getOrDefault(o.getId(), 0L);
        }
    }

    @Transactional(readOnly = true)
    public Context context(AuthUser user) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : uses.liveCounts()) counts.put((Long) row[0], (Long) row[1]);
        boolean first = user != null && orders.countByUserIdAndStatusNot(user.id(), OrderStatus.CANCELLED) == 0;
        return new Context(offers.findAll(org.springframework.data.domain.Sort.by("id")), counts, user, first, clock.instant());
    }

    public static boolean available(Offer o, long usesCount, Instant now) {
        LocalDate day = Shop.day(now);
        return o.isActive()
                && (o.getStarts() == null || !o.getStarts().isAfter(day))
                && (o.getEnds() == null || !o.getEnds().isBefore(day))
                && (o.getMaxUses() == 0 || usesCount < o.getMaxUses());
    }

    /** Whether the shopper may use the offer at all. Personal offers belong to exactly one account. */
    static boolean matches(Offer o, AuthUser user, boolean first, Product product) {
        return switch (o.getScope()) {
            case FIRST_BUYER -> first;
            case PERSONAL -> user != null && (o.getUserId() != null ? o.getUserId().equals(user.id())
                    : user.email().equalsIgnoreCase(o.getTarget()));
            case CATEGORY -> product != null && product.categoryCode().equals(o.getTarget());
            case BRAND -> product != null && product.brand().equalsIgnoreCase(o.getTarget());
            case PRODUCT -> product != null && String.valueOf(product.getId()).equals(o.getTarget());
            case ALL -> true;
        };
    }

    /** Whether a coupon or a personal offer discounts this product. */
    static boolean itemMatches(Offer o, Product p) {
        return switch (o.getItemScope()) {
            case CATEGORY -> p.categoryCode().equals(o.getItemTarget());
            case PRODUCT -> String.valueOf(p.getId()).equals(o.getItemTarget());
            case BRAND -> p.brand().equalsIgnoreCase(o.getItemTarget());
            case ALL -> true;
        };
    }

    static long reduction(long base, Offer o) {
        return Math.min(base, switch (o.getEffect()) {
            case PERCENT -> Money.percent(base, o.getAmount());
            case FIXED -> o.getAmount();
            default -> 0;
        });
    }

    public record ItemPrice(long unit, Offer campaign) {
    }

    /** The best price of a product: its own discount or the best automatic campaign (no code, no minimum). */
    public ItemPrice itemPrice(Product p, Context ctx) {
        long unit = p.discountedPrice();
        Offer campaign = null;
        for (Offer o : ctx.offers()) {
            if (o.getCode() != null || o.getMinimum() > 0 || !available(o, ctx.usesOf(o), ctx.now())
                    || !matches(o, ctx.user(), ctx.first(), p) || !itemMatches(o, p)) continue;
            long candidate = p.getPrice() - reduction(p.getPrice(), o);
            if (candidate < unit) {
                unit = candidate;
                campaign = o;
            }
        }
        return new ItemPrice(unit, campaign);
    }

    // ---------------------------------------------------------------- quote

    public record CartLine(Product product, int quantity) {
    }

    public record Checkout(String code, long spend, String city, DeliveryMethod method, Long addressId, Tender tender) {
        public Checkout {
            code = code == null ? "" : code;
            city = city == null ? "Алматы" : city;
            method = method == null ? DeliveryMethod.COURIER : method;
            tender = tender == null ? Tender.CARD_DEMO : tender;
        }
    }

    public record QuoteLine(Long productId, String name, int quantity, long unitPrice, long listPrice, Long unitCost,
                            long couponShare, long bonusShare) {
        public long amount() {
            return unitPrice * quantity;
        }
    }

    public record Quote(List<QuoteLine> lines, long goods, long autoDiscount, long discount, long net, long fee, long spend,
                        long total, long limit, int rate, long earn, long gift, List<Long> used, String code, Instant eta,
                        String signature) {
    }

    /**
     * Prices the cart: campaign prices, coupon, bonus spending limit, delivery fee, gift bonuses and
     * earned bonuses. Coupon and bonus amounts are split over the lines by differences of rounded
     * running totals, so the parts always add up to the whole to the last tiyn.
     */
    public Quote quote(AuthUser user, List<CartLine> cart, Checkout in) {
        Context ctx = context(user);
        Instant now = ctx.now();
        Set<Long> used = new LinkedHashSet<>();
        List<Long> units = new ArrayList<>();
        long goods = 0, autoDiscount = 0;
        for (CartLine line : cart) {
            ItemPrice price = itemPrice(line.product(), ctx);
            if (price.campaign() != null) used.add(price.campaign().getId());
            units.add(price.unit());
            goods = Math.addExact(goods, Math.multiplyExact(price.unit(), line.quantity()));
            autoDiscount += (line.product().getPrice() - price.unit()) * line.quantity();
        }

        String code = in.code().trim().toUpperCase(Locale.ROOT);
        Offer coupon = code.isEmpty() ? null : ctx.offers().stream().filter(o -> code.equals(o.getCode())).findFirst().orElse(null);
        long eligible = 0;
        if (coupon != null) {
            for (int i = 0; i < cart.size(); i++) {
                if (itemMatches(coupon, cart.get(i).product())) eligible += units.get(i) * cart.get(i).quantity();
            }
        }
        if (!code.isEmpty()) {
            need(coupon != null && available(coupon, ctx.usesOf(coupon), now) && goods >= coupon.getMinimum()
                    && matches(coupon, user, ctx.first(), null)
                    && (coupon.getEffect() == OfferEffect.FREE_DELIVERY || coupon.getEffect() == OfferEffect.GIFT || eligible > 0)
                    && (coupon.getPerUserLimit() == 0 || user == null || uses.liveUsesBy(coupon.getId(), user.id()) < 1),
                    "invalidCoupon");
            used.add(coupon.getId());
        }
        long discount = coupon == null ? 0 : reduction(eligible, coupon);
        long net = goods - discount;

        long limit = 0;
        if (net >= settings.number("bonusMinimum", 0)) {
            limit = Math.max(0, Math.min(net, Math.min(settings.number("bonusCap", 0), user == null ? 0 : bonus.balance(user.id()))));
        }
        need(in.spend() >= 0 && in.spend() <= limit, "bonusLimit");

        final long netFinal = net;
        List<Offer> automatic = ctx.offers().stream()
                .filter(o -> o.getCode() == null && available(o, ctx.usesOf(o), now) && netFinal >= o.getMinimum()
                        && matches(o, user, ctx.first(), null))
                .toList();
        Offer shipping = coupon != null && coupon.getEffect() == OfferEffect.FREE_DELIVERY ? coupon
                : automatic.stream().filter(o -> o.getEffect() == OfferEffect.FREE_DELIVERY).findFirst().orElse(null);
        boolean local = Cities.LOCAL.contains(in.city());
        long fee = in.method() == DeliveryMethod.PICKUP || shipping != null ? 0
                : local ? Shop.LOCAL_DELIVERY_FEE : Shop.REGIONAL_DELIVERY_FEE;
        if (shipping != null && in.method() == DeliveryMethod.COURIER) used.add(shipping.getId());

        List<Offer> giftCandidates = new ArrayList<>(automatic);
        if (coupon != null) giftCandidates.add(coupon);
        Offer gift = giftCandidates.stream().filter(o -> o.getEffect() == OfferEffect.GIFT)
                .max(Comparator.comparingLong(Offer::getAmount)).orElse(null);
        if (gift != null) used.add(gift.getId());

        List<QuoteLine> lines = new ArrayList<>();
        long eligibleBefore = 0, netBefore = 0;
        for (int i = 0; i < cart.size(); i++) {
            Product p = cart.get(i).product();
            int qty = cart.get(i).quantity();
            long gross = units.get(i) * qty;
            boolean applies = coupon != null && eligible > 0 && itemMatches(coupon, p);
            long couponShare = applies ? Money.cumulative(discount, eligibleBefore + gross, eligible) - Money.cumulative(discount, eligibleBefore, eligible) : 0;
            if (applies) eligibleBefore += gross;
            long lineNet = gross - couponShare;
            long bonusShare = net > 0 ? Money.cumulative(in.spend(), netBefore + lineNet, net) - Money.cumulative(in.spend(), netBefore, net) : 0;
            netBefore += lineNet;
            lines.add(new QuoteLine(p.getId(), p.getName(), qty, units.get(i), p.getPrice(), p.getCost(), couponShare, bonusShare));
        }

        long paid = net - in.spend();
        long total = Math.addExact(paid, fee);
        int rate = loyalty.earnRate(user == null ? null : user.id());
        long earn = Money.percent(paid, rate);
        long giftAmount = gift == null ? 0 : gift.getAmount();
        int days = in.method() == DeliveryMethod.PICKUP ? 1 : local ? 2 : 4;
        List<Long> usedList = List.copyOf(used);
        String signature = signature(lines, discount, fee, total, earn, giftAmount, usedList);
        return new Quote(lines, goods, autoDiscount, discount, net, fee, in.spend(), total, limit, rate, earn, giftAmount,
                usedList, code, now.plus(Duration.ofDays(days)), signature);
    }

    /**
     * Fingerprint of what the shopper saw. Checkout is refused with "quoteChanged" when a price,
     * discount or fee changed between the moment the total was shown and the moment of ordering.
     */
    static String signature(List<QuoteLine> lines, long discount, long fee, long total, long earn, long gift, List<Long> used) {
        StringBuilder s = new StringBuilder();
        for (QuoteLine l : lines) s.append(l.productId()).append(':').append(l.quantity()).append(':').append(l.unitPrice()).append(';');
        s.append(discount).append('|').append(fee).append('|').append(total).append('|').append(earn).append('|').append(gift).append('|').append(used);
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 12);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- campaigns

    public record OfferView(Long id, String title, String code, OfferEffect effect, long amount, OfferScope scope, String target,
                            LocalDate starts, LocalDate ends, long minimum, int maxUses, boolean active, Long userId,
                            ItemScope itemScope, String itemTarget, int perUserLimit, OfferSource source, long uses,
                            boolean available) {
    }

    public OfferView view(Offer o, Context ctx) {
        long n = ctx.usesOf(o);
        return new OfferView(o.getId(), o.getTitle(), o.getCode(), o.getEffect(), o.getAmount(), o.getScope(), o.getTarget(),
                o.getStarts(), o.getEnds(), o.getMinimum(), o.getMaxUses(), o.isActive(), o.getUserId(), o.getItemScope(),
                o.getItemTarget(), o.getPerUserLimit(), o.getSource(), n, available(o, n, ctx.now()));
    }

    @Transactional(readOnly = true)
    public List<OfferView> campaigns() {
        Context ctx = context(null);
        return ctx.offers().stream().sorted(Comparator.comparing(Offer::getId).reversed()).map(o -> view(o, ctx)).toList();
    }

    /** Offers a shopper can see: public campaigns and coupons plus their personal offers. */
    @Transactional(readOnly = true)
    public List<OfferView> visibleOffers(AuthUser user) {
        Context ctx = context(user);
        return ctx.offers().stream()
                .filter(o -> available(o, ctx.usesOf(o), ctx.now()))
                .filter(o -> o.getScope() != OfferScope.PERSONAL || matches(o, user, ctx.first(), null))
                .filter(o -> o.getScope() != OfferScope.FIRST_BUYER || user == null || ctx.first())
                .map(o -> view(o, ctx)).toList();
    }

    @Transactional(readOnly = true)
    public List<OfferView> personalOffers(Long userId) {
        Context ctx = context(null);
        return ctx.offers().stream().filter(o -> userId.equals(o.getUserId()))
                .sorted(Comparator.comparing(Offer::getId).reversed()).map(o -> view(o, ctx)).toList();
    }

    public record CampaignDraft(String title, String code, OfferEffect effect, long amount, OfferScope scope, String target,
                                LocalDate starts, LocalDate ends, long minimum, int maxUses, boolean active,
                                ItemScope itemScope, String itemTarget, int perUserLimit) {
    }

    @Transactional
    public Long saveCampaign(Long adminId, CampaignDraft d, Long id) {
        String code = d.code() == null || d.code().isBlank() ? null : d.code().trim().toUpperCase(Locale.ROOT);
        ItemScope itemScope = d.itemScope() == null ? ItemScope.ALL : d.itemScope();
        String itemTarget = d.itemTarget() == null ? "" : d.itemTarget().trim();
        String target = d.target() == null ? "" : d.target().trim();
        OfferScope scope = d.scope() == null ? OfferScope.ALL : d.scope();
        need(d.title() != null && !d.title().isBlank() && d.title().trim().length() <= 80 && d.effect() != null
                && within(d.amount()) && within(d.minimum()) && within(d.maxUses())
                && (d.effect() != OfferEffect.PERCENT || d.amount() <= 100)
                && (d.starts() == null || d.ends() == null || !d.starts().isAfter(d.ends()))
                && (code == null || CAMPAIGN_CODE.matcher(code).matches())
                && validItemScope(itemScope, itemTarget) && (d.perUserLimit() == 0 || d.perUserLimit() == 1), "invalidOffer");
        need(!EnumSet.of(OfferScope.PRODUCT, OfferScope.CATEGORY, OfferScope.BRAND, OfferScope.PERSONAL).contains(scope) || !target.isEmpty(), "invalidOffer");
        // Codes are typed at checkout: they belong to everyone or to one shopper, and may narrow the goods.
        need(code == null || scope == OfferScope.ALL || scope == OfferScope.PERSONAL, "invalidOffer");
        boolean reducing = d.effect() == OfferEffect.PERCENT || d.effect() == OfferEffect.FIXED;
        need(!EnumSet.of(OfferScope.PRODUCT, OfferScope.CATEGORY, OfferScope.BRAND).contains(scope) || reducing, "invalidOffer");
        need(itemScope == ItemScope.ALL || reducing, "invalidOffer");
        need(code != null || d.minimum() == 0 || d.effect() == OfferEffect.FREE_DELIVERY || d.effect() == OfferEffect.GIFT, "invalidOffer");

        Offer offer = id == null ? new Offer() : offers.findById(id).orElseThrow(() -> new BusinessException("invalidOffer"));
        Map<String, Object> before = id == null ? null : snapshot(offer);
        Long previousOwner = offer.getUserId();
        if (code != null) {
            offers.findByCodeIgnoreCase(code).filter(o -> !o.getId().equals(id)).ifPresent(o -> {
                throw new BusinessException("codeTaken");
            });
        }
        Long owner = scope == OfferScope.PERSONAL ? users.findByEmail(target.toLowerCase(Locale.ROOT)).map(User::getId).orElse(null) : null;
        if (scope == OfferScope.PERSONAL && code != null) need(owner != null, "customerMissing");
        offer.setTitle(d.title().trim());
        offer.setCode(code);
        offer.setEffect(d.effect());
        offer.setAmount(d.amount());
        offer.setScope(scope);
        offer.setTarget(target);
        offer.setStarts(d.starts());
        offer.setEnds(d.ends());
        offer.setMinimum(d.minimum());
        offer.setMaxUses(d.maxUses());
        offer.setActive(d.active());
        offer.setUserId(owner);
        offer.setItemScope(itemScope);
        offer.setItemTarget(itemTarget);
        offer.setPerUserLimit(d.perUserLimit());
        if (id == null) {
            offer.setSource(OfferSource.CAMPAIGN);
            offer.setCreatedAt(clock.instant());
        }
        offers.save(offer);
        if (owner != null && !owner.equals(previousOwner)) {
            notifications.notify(owner, "personalOffer", code != null ? code : offer.getTitle(),
                    NotificationService.route("personalOffers", null), "personalOffer:" + offer.getId() + ":" + owner);
        }
        audit.record(adminId, id == null ? "offerCreate" : "offerEdit", "offer", offer.getId(), before, snapshot(offer), "");
        return offer.getId();
    }

    /** Campaigns are never deleted once used (orders refer to them); they are switched off instead. */
    @Transactional
    public void setActive(Long adminId, Long id, boolean active) {
        Offer offer = offers.findById(id).orElseThrow(() -> new BusinessException("invalidOffer"));
        boolean before = offer.isActive();
        offer.setActive(active);
        audit.record(adminId, "offerEdit", "offer", id, Map.of("active", before), Map.of("active", active), "");
    }

    public record PersonalOfferDraft(Long userId, String code, OfferEffect effect, long amount, ItemScope itemScope, String itemTarget,
                                     long minimum, LocalDate starts, LocalDate ends, int maxUses, boolean singleUse, boolean active,
                                     String title) {
    }

    /** A coupon that only one customer can redeem. Ownership is checked in quote(), not in the interface. */
    @Transactional
    public Long createPersonalOffer(Long adminId, PersonalOfferDraft d, OfferSource source) {
        String code = d.code() == null ? "" : d.code().trim().toUpperCase(Locale.ROOT);
        ItemScope itemScope = d.itemScope() == null ? ItemScope.ALL : d.itemScope();
        String itemTarget = d.itemTarget() == null ? "" : d.itemTarget().trim();
        need(PERSONAL_CODE.matcher(code).matches(), "invalidOffer");
        need(EnumSet.of(OfferEffect.PERCENT, OfferEffect.FIXED, OfferEffect.FREE_DELIVERY).contains(d.effect()), "invalidOffer");
        need(d.amount() >= 0 && (d.effect() != OfferEffect.PERCENT || (d.amount() >= 1 && d.amount() <= 100))
                && (d.effect() != OfferEffect.FIXED || d.amount() > 0), "invalidOffer");
        need(validItemScope(itemScope, itemTarget) && (itemScope == ItemScope.ALL || d.effect() != OfferEffect.FREE_DELIVERY), "invalidOffer");
        need(d.minimum() >= 0 && d.maxUses() >= 0, "invalidOffer");
        need(d.starts() == null || d.ends() == null || !d.starts().isAfter(d.ends()), "invalidOffer");
        User user = d.userId() == null ? null : users.findById(d.userId()).orElse(null);
        need(user != null && user.getRole() == Role.CUSTOMER, "customerMissing");
        need(!offers.existsByCodeIgnoreCase(code), "codeTaken");
        Offer o = new Offer();
        o.setTitle(d.title() == null || d.title().isBlank() ? code : d.title().trim());
        o.setCode(code);
        o.setEffect(d.effect());
        o.setAmount(d.effect() == OfferEffect.FREE_DELIVERY ? 0 : d.amount());
        o.setScope(OfferScope.PERSONAL);
        o.setTarget(user.getEmail());
        o.setStarts(d.starts());
        o.setEnds(d.ends());
        o.setMinimum(d.minimum());
        o.setMaxUses(d.maxUses());
        o.setActive(d.active());
        o.setUserId(user.getId());
        o.setItemScope(itemScope);
        o.setItemTarget(itemTarget);
        o.setPerUserLimit(d.singleUse() ? 1 : 0);
        o.setSource(source);
        o.setCreatedAt(clock.instant());
        offers.save(o);
        notifications.notify(user.getId(), "personalOffer", code, NotificationService.route("personalOffers", null), "personalOffer:" + o.getId());
        audit.record(adminId, "personalOffer", "offer", o.getId(), null, snapshot(o), "");
        return o.getId();
    }

    /** Tells a shopper once about each automatic campaign available to them. */
    @Transactional
    public void discoverOffers(AuthUser user) {
        if (user == null) return;
        Context ctx = context(user);
        for (Offer o : ctx.offers()) {
            if (o.getCode() != null || !available(o, ctx.usesOf(o), ctx.now())) continue;
            if (o.getScope() == OfferScope.PERSONAL && !matches(o, user, ctx.first(), null)) continue;
            if (seen.existsByUserIdAndOfferId(user.id(), o.getId())) continue;
            CampaignSeen s = new CampaignSeen();
            s.setUserId(user.id());
            s.setOfferId(o.getId());
            seen.save(s);
            notifications.notify(user.id(), "promotion", o.getTitle(), Map.of("page", "catalog", "offerId", o.getId()));
        }
    }

    // ---------------------------------------------------------------- bonus rules

    public record Rules(long bonusRate, long bonusMinimum, long bonusCap, long reviewBonus) {
    }

    public Rules rules() {
        return new Rules(loyalty.baseRate(), settings.number("bonusMinimum", 0), settings.number("bonusCap", 0),
                settings.number("reviewBonus", 0));
    }

    @Transactional
    public void setRules(Long adminId, Rules r) {
        need(within(r.bonusRate()) && within(r.bonusMinimum()) && within(r.bonusCap()) && within(r.reviewBonus())
                && r.bonusRate() <= 100, "invalidRange");
        Rules before = rules();
        loyalty.levels().stream().filter(l -> l.getThreshold() == 0).forEach(l -> l.setRate((int) r.bonusRate()));
        settings.set("bonusMinimum", String.valueOf(r.bonusMinimum()));
        settings.set("bonusCap", String.valueOf(r.bonusCap()));
        settings.set("reviewBonus", String.valueOf(r.reviewBonus()));
        audit.record(adminId, "bonusRules", "settings", null, before, r, "");
    }

    // ---------------------------------------------------------------- helpers

    private static boolean within(long v) {
        return v >= 0 && v <= MAX;
    }

    private static final Set<String> CATEGORY_CODES = Set.of("laptops", "macbooks", "ssd", "motherboards", "gpus", "ram",
            "mice", "keyboards", "headphones", "microphones", "mousePads");

    private static boolean validItemScope(ItemScope scope, String target) {
        return (scope == ItemScope.ALL ? target.isEmpty() : !target.isEmpty())
                && (scope != ItemScope.CATEGORY || CATEGORY_CODES.contains(target))
                && (scope != ItemScope.PRODUCT || target.matches("^\\d+$"));
    }

    private static Map<String, Object> snapshot(Offer o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", o.getTitle());
        m.put("code", o.getCode());
        m.put("effect", o.getEffect());
        m.put("amount", o.getAmount());
        m.put("scope", o.getScope());
        m.put("target", o.getTarget());
        m.put("itemScope", o.getItemScope());
        m.put("itemTarget", o.getItemTarget());
        m.put("starts", o.getStarts() == null ? null : o.getStarts().toString());
        m.put("ends", o.getEnds() == null ? null : o.getEnds().toString());
        m.put("minimum", o.getMinimum());
        m.put("maxUses", o.getMaxUses());
        m.put("active", o.isActive());
        return m;
    }
}
