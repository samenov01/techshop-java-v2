package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Storefront reads: products with the price the shopper actually pays, search, filters, sorting,
 * collections and recommendations. Everything is computed from the database on each request.
 */
@Service
public class CatalogService {
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final ReviewRepository reviews;
    private final ReviewReplyRepository replies;
    private final FavoriteRepository favorites;
    private final StockSubscriptionRepository subscriptions;
    private final PricingService pricing;
    private final EntityManager em;

    public CatalogService(ProductRepository products, CategoryRepository categories, ReviewRepository reviews,
                          ReviewReplyRepository replies, FavoriteRepository favorites, StockSubscriptionRepository subscriptions,
                          PricingService pricing, EntityManager em) {
        this.products = products;
        this.categories = categories;
        this.reviews = reviews;
        this.replies = replies;
        this.favorites = favorites;
        this.subscriptions = subscriptions;
        this.pricing = pricing;
        this.em = em;
    }

    /** Product as the shopper sees it. discount and salePrice already include the best campaign. */
    public record ProductView(Long id, String category, String name, String brand, String description, String descriptionKk,
                              String descriptionEn, long price, long salePrice, double discount, int stock, String image,
                              boolean active, Long offerId, String offerTitle, String offerEnds, String sku, String model,
                              String subcategory, int warrantyMonths, double rating, long reviewCount, long sold,
                              Map<String, String> specs, Long cost, Integer minStock, Integer defective, Integer ownDiscount) {
    }

    public record CategoryView(String code, String nameRu, String nameKk, String nameEn, long count) {
    }

    /** Statistics shared by all product views of one request. */
    private record Stats(Map<Long, double[]> ratings, Map<Long, Long> sold, Map<Long, Map<String, String>> specs) {
    }

    private Stats stats() {
        Map<Long, double[]> ratings = new HashMap<>();
        for (Object[] r : reviews.ratingSummary()) ratings.put((Long) r[0], new double[]{((Number) r[1]).doubleValue(), ((Number) r[2]).doubleValue()});
        Map<Long, Map<String, String>> specs = new HashMap<>();
        for (Object[] r : em.createQuery("select s.product.id, s.specKey, s.specValue from ProductSpec s order by s.product.id, s.sortOrder", Object[].class).getResultList()) {
            specs.computeIfAbsent((Long) r[0], k -> new LinkedHashMap<>()).put((String) r[1], (String) r[2]);
        }
        return new Stats(ratings, sales(), specs);
    }

    /** Units sold in completed orders per product: "popular" and "bestsellers". */
    public Map<Long, Long> sales() {
        Map<Long, Long> sold = new HashMap<>();
        for (Object[] r : em.createQuery("""
                select l.productId, sum(l.quantity) from OrderLine l where l.order.status = :s group by l.productId""", Object[].class)
                .setParameter("s", OrderStatus.COMPLETED).getResultList()) {
            sold.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return sold;
    }

    private ProductView view(Product p, PricingService.Context ctx, Stats stats, boolean admin) {
        PricingService.ItemPrice price = pricing.itemPrice(p, ctx);
        Offer campaign = price.campaign();
        double discount = campaign == null ? p.getDiscount() : Math.round(10000 * (1 - (double) price.unit() / p.getPrice())) / 100.0;
        double[] rating = stats.ratings().getOrDefault(p.getId(), new double[]{0, 0});
        return new ProductView(p.getId(), p.categoryCode(), p.getName(), p.brand(), p.getDescription(), p.getDescriptionKk(),
                p.getDescriptionEn(), p.getPrice(), price.unit(), discount, p.getStock(),
                p.getImage() == null ? null : "/img/products/" + p.getImage(), p.isActive(),
                campaign == null ? null : campaign.getId(), campaign == null ? null : campaign.getTitle(),
                campaign == null || campaign.getEnds() == null ? null : campaign.getEnds().toString(),
                p.getSku(), p.getModel(), p.getSubcategory(), p.getWarrantyMonths(),
                Math.round(rating[0] * 10) / 10.0, (long) rating[1], stats.sold().getOrDefault(p.getId(), 0L),
                stats.specs().getOrDefault(p.getId(), Map.of()),
                admin ? p.getCost() : null, admin ? p.getMinStock() : null, admin ? p.getDefective() : null,
                admin ? p.getDiscount() : null);
    }

    @Transactional(readOnly = true)
    public List<CategoryView> categories() {
        Map<String, Long> counts = products.findByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .collect(Collectors.groupingBy(Product::categoryCode, Collectors.counting()));
        return categories.findAllByOrderBySortOrder().stream()
                .map(c -> new CategoryView(c.getCode(), c.getNameRu(), c.getNameKk(), c.getNameEn(), counts.getOrDefault(c.getCode(), 0L)))
                .toList();
    }

    public enum Sort { DEFAULT, POPULAR, PRICE_ASC, PRICE_DESC, RATING, NEWEST, DISCOUNT }

    public enum Collection { POPULAR, NEW_ITEMS, BEST_SELLERS, SPECIALS, DEALS, RECOMMENDED }

    /** Catalog filters. All are optional; blank values are ignored. */
    public record Filter(String q, String category, String brand, String subcategory, Long minPrice, Long maxPrice,
                         boolean inStock, boolean sale, Long offerId, Sort sort, Collection collection,
                         Map<String, String> specs) {
    }

    @Transactional(readOnly = true)
    public List<ProductView> list(AuthUser user, String ownerKey, Filter f) {
        PricingService.Context ctx = pricing.context(user);
        Stats stats = stats();
        Map<String, Category> cats = categories.findAll().stream().collect(Collectors.toMap(Category::getCode, Function.identity()));
        String q = f.q() == null ? "" : f.q().trim().toLowerCase(Locale.ROOT);
        List<ProductView> list = products.findByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .filter(p -> blank(f.category()) || p.categoryCode().equals(f.category()))
                .filter(p -> blank(f.brand()) || p.brand().equalsIgnoreCase(f.brand()))
                .filter(p -> blank(f.subcategory()) || p.getSubcategory().equals(f.subcategory()))
                .filter(p -> q.isEmpty() || matches(p, q, cats.get(p.categoryCode())))
                .map(p -> view(p, ctx, stats, false))
                .filter(v -> f.minPrice() == null || v.salePrice() >= f.minPrice())
                .filter(v -> f.maxPrice() == null || v.salePrice() <= f.maxPrice())
                .filter(v -> !f.inStock() || v.stock() > 0)
                .filter(v -> !f.sale() || v.discount() > 0)
                .filter(v -> f.offerId() == null || f.offerId().equals(v.offerId()))
                .filter(v -> f.specs() == null || f.specs().entrySet().stream()
                        .allMatch(e -> blank(e.getValue()) || e.getValue().equals(v.specs().get(e.getKey()))))
                .collect(Collectors.toCollection(ArrayList::new));
        if (f.collection() != null) list = collection(list, f.collection(), user, ownerKey);
        Comparator<ProductView> order = switch (f.sort() == null ? Sort.DEFAULT : f.sort()) {
            case POPULAR -> Comparator.comparingLong(ProductView::sold).reversed();
            case PRICE_ASC -> Comparator.comparingLong(ProductView::salePrice);
            case PRICE_DESC -> Comparator.comparingLong(ProductView::salePrice).reversed();
            case RATING -> Comparator.comparingDouble(ProductView::rating).reversed();
            case NEWEST -> Comparator.comparingLong(ProductView::id).reversed();
            case DISCOUNT -> Comparator.comparingDouble(ProductView::discount).reversed();
            case DEFAULT -> null;
        };
        if (order != null) list.sort(order);
        return list;
    }

    /** Search matches the name, the brand, the model, the SKU or the category name in any language. */
    private static boolean matches(Product p, String q, Category c) {
        return p.getName().toLowerCase(Locale.ROOT).contains(q)
                || p.brand().toLowerCase(Locale.ROOT).contains(q)
                || p.getModel().toLowerCase(Locale.ROOT).contains(q)
                || (p.getSku() != null && p.getSku().toLowerCase(Locale.ROOT).contains(q))
                || (c != null && (c.getNameRu().toLowerCase(Locale.ROOT).contains(q) || c.getNameKk().toLowerCase(Locale.ROOT).contains(q)
                || c.getNameEn().toLowerCase(Locale.ROOT).contains(q)));
    }

    private List<ProductView> collection(List<ProductView> active, Collection key, AuthUser user, String ownerKey) {
        Set<Long> liked = ownerKey == null ? Set.of() : favorites.findByOwnerKeyOrderByIdDesc(ownerKey).stream().map(Favorite::getProductId).collect(Collectors.toSet());
        Set<String> likedCategories = active.stream().filter(v -> liked.contains(v.id())).map(ProductView::category).collect(Collectors.toSet());
        List<ProductView> out = new ArrayList<>(active);
        switch (key) {
            case NEW_ITEMS -> out.sort(Comparator.comparingLong(ProductView::id).reversed());
            case SPECIALS -> out.removeIf(v -> v.offerId() == null);
            case DEALS -> {
                out.removeIf(v -> v.discount() <= 0);
                out.sort(Comparator.comparingDouble(ProductView::discount).reversed());
            }
            case BEST_SELLERS -> {
                out.removeIf(v -> v.sold() <= 0);
                out.sort(Comparator.comparingLong(ProductView::sold).reversed());
            }
            case POPULAR -> out.sort(Comparator.comparingLong(ProductView::sold).reversed().thenComparing(Comparator.comparingInt(ProductView::stock).reversed()));
            case RECOMMENDED -> {
                Map<String, Long> likes = interests(user, ownerKey);
                out.removeIf(v -> v.stock() <= 0);
                out.sort(Comparator.comparingDouble((ProductView v) -> likes.getOrDefault(v.category(), 0L) * 3 + v.sold() + v.discount() / 5
                        + (likedCategories.contains(v.category()) ? 1 : 0)).reversed());
                if (out.size() > 12) out = new ArrayList<>(out.subList(0, 12));
            }
        }
        return out;
    }

    /** Interest weights per category: favorites count 2, delivered purchases count 3 per unit. */
    private Map<String, Long> interests(AuthUser user, String ownerKey) {
        Map<String, Long> weights = new HashMap<>();
        if (ownerKey != null) {
            for (String c : em.createQuery("select p.category.code from Favorite f, Product p where p.id = f.productId and f.ownerKey = :o", String.class)
                    .setParameter("o", ownerKey).getResultList()) weights.merge(c, 2L, Long::sum);
        }
        if (user != null) {
            for (Object[] r : em.createQuery("""
                    select p.category.code, sum(l.quantity) from OrderLine l, Product p
                    where p.id = l.productId and l.order.user.id = :u and l.order.stage = :s group by p.category.code""", Object[].class)
                    .setParameter("u", user.id()).setParameter("s", Stage.DELIVERED).getResultList()) {
                weights.merge((String) r[0], 3 * ((Number) r[1]).longValue(), Long::sum);
            }
        }
        return weights;
    }

    @Transactional(readOnly = true)
    public List<ProductView> all(AuthUser user, boolean admin) {
        PricingService.Context ctx = pricing.context(user);
        Stats stats = stats();
        return (admin ? products.findAllByOrderBySortOrderAscIdAsc() : products.findByActiveTrueOrderBySortOrderAscIdAsc())
                .stream().map(p -> view(p, ctx, stats, admin)).toList();
    }

    public record ReviewView(Long id, Long productId, String author, int rating, String body, String createdAt, boolean verified,
                             String reply, String replyAt) {
    }

    public record ProductDetail(ProductView product, List<ReviewView> reviews, boolean favorite, boolean stockAlert) {
    }

    @Transactional(readOnly = true)
    public ProductDetail detail(Long id, AuthUser user, String ownerKey) {
        Product p = products.findById(id).filter(Product::isActive).orElseThrow(() -> new BusinessException("unavailable"));
        ProductView v = view(p, pricing.context(user), stats(), false);
        boolean favorite = ownerKey != null && favorites.findByOwnerKeyAndProductId(ownerKey, id).isPresent();
        boolean alert = user != null && subscriptions.findByUserIdAndProductId(user.id(), id).isPresent();
        return new ProductDetail(v, reviewsOf(id), favorite, alert);
    }

    public List<ReviewView> reviewsOf(Long productId) {
        return reviews.findByProductIdOrderByIdDesc(productId).stream().map(this::review).toList();
    }

    ReviewView review(Review r) {
        Optional<ReviewReply> reply = replies.findById(r.getId());
        return new ReviewView(r.getId(), r.getProductId(), r.getAuthor(), r.getRating(), r.getBody(), r.getCreatedAt().toString(),
                r.getOrderId() != null, reply.map(ReviewReply::getBody).orElse(null),
                reply.map(x -> x.getUpdatedAt().toString()).orElse(null));
    }

    // ---------------------------------------------------------------- recommendations

    public record Recommendations(List<ProductView> similar, List<ProductView> boughtTogether, List<ProductView> accessories,
                                  List<ProductView> deals) {
    }

    private static final Set<String> PERIPHERALS = Set.of("mice", "keyboards", "headphones");

    private static String compareGroup(String category) {
        return "macbooks".equals(category) ? "laptops" : category;
    }

    /**
     * Deterministic scoring over the shop's own data (no external AI): similar products close in
     * price, products bought together in completed orders, accessories by category rules, and deals
     * in the shopper's interest categories. Hidden and sold-out products are never suggested.
     */
    @Transactional(readOnly = true)
    public Recommendations recommendations(Long productId, AuthUser user, String ownerKey) {
        List<ProductView> all = all(user, false);
        ProductView base = all.stream().filter(v -> v.id().equals(productId)).findFirst().orElseThrow(() -> new BusinessException("unavailable"));
        Map<String, Long> likes = interests(user, ownerKey);
        List<ProductView> buyable = all.stream().filter(v -> v.stock() > 0 && !v.id().equals(productId)).toList();
        Function<ProductView, Double> score = v -> v.sold() * 2.0 + likes.getOrDefault(v.category(), 0L) + v.discount() / 10;
        long price = base.salePrice();

        List<ProductView> similar = buyable.stream()
                .filter(v -> compareGroup(v.category()).equals(compareGroup(base.category())))
                .sorted(Comparator.comparingDouble((ProductView v) -> 10 - Math.min(10, Math.abs(v.salePrice() - price) / (double) Math.max(1, price) * 10)
                        + (v.brand().equals(base.brand()) ? 2 : 0)
                        + (!v.subcategory().isEmpty() && v.subcategory().equals(base.subcategory()) ? 3 : 0)
                        + score.apply(v) / 10).reversed())
                .limit(6).toList();

        Map<Long, Long> together = new HashMap<>();
        for (Object[] r : em.createQuery("""
                select b.productId, count(b) from OrderLine a, OrderLine b
                where b.order = a.order and b.productId <> a.productId and a.productId = :p and a.order.status = :s
                group by b.productId""", Object[].class)
                .setParameter("p", productId).setParameter("s", OrderStatus.COMPLETED).getResultList()) {
            together.put((Long) r[0], (Long) r[1]);
        }
        List<ProductView> boughtTogether = buyable.stream().filter(v -> together.containsKey(v.id()))
                .sorted(Comparator.comparingLong((ProductView v) -> together.get(v.id())).reversed().thenComparing(score, Comparator.reverseOrder()))
                .limit(6).toList();

        List<ProductView> accessories = new ArrayList<>(switch (base.category()) {
            case "laptops", "macbooks" -> buyable.stream().filter(v -> PERIPHERALS.contains(v.category())
                    || ("ssd".equals(v.category()) && v.specs().getOrDefault("formFactor", "").matches(".*(M\\.2|NVMe).*")
                    && base.specs().getOrDefault("storageSlot", "").contains(v.specs().getOrDefault("formFactor", "").replaceAll("\\D", "")))).toList();
            case "motherboards" -> buyable.stream().filter(v -> ("ram".equals(v.category())
                    && v.specs().getOrDefault("memoryType", "").equalsIgnoreCase(base.specs().getOrDefault("memoryType", "")))
                    || "ssd".equals(v.category()) || "gpus".equals(v.category())).toList();
            case "ram", "ssd", "gpus" -> buyable.stream().filter(v -> "motherboards".equals(v.category())
                    && (!"ram".equals(base.category()) || v.specs().getOrDefault("memoryType", "").equalsIgnoreCase(base.specs().getOrDefault("memoryType", "")))).toList();
            default -> buyable.stream().filter(v -> !v.category().equals(base.category())
                    && Set.of("mice", "keyboards", "headphones", "mousePads", "microphones").contains(v.category())).toList();
        });
        accessories.sort(Comparator.comparingInt((ProductView v) -> "ssd".equals(v.category()) || "ram".equals(v.category()) ? 1 : 0).reversed()
                .thenComparing(score, Comparator.reverseOrder()));
        if (accessories.size() > 6) accessories = accessories.subList(0, 6);

        List<ProductView> deals = buyable.stream().filter(v -> v.discount() > 0)
                .sorted(Comparator.comparingLong((ProductView v) -> likes.getOrDefault(v.category(), 0L)).reversed()
                        .thenComparing(Comparator.comparingDouble(ProductView::discount).reversed()))
                .limit(6).toList();
        return new Recommendations(similar, boughtTogether, List.copyOf(accessories), deals);
    }

    /** Product views for the given ids, in that order (cart, favorites, comparison). */
    @Transactional(readOnly = true)
    public List<ProductView> byIds(List<Long> ids, AuthUser user) {
        Map<Long, ProductView> map = all(user, false).stream().collect(Collectors.toMap(ProductView::id, Function.identity()));
        return ids.stream().map(map::get).filter(Objects::nonNull).toList();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank() || "all".equals(s);
    }
}
