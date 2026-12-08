package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.*;
import java.util.regex.Pattern;

import static kz.techshop.common.BusinessException.need;

/**
 * Administrator product management. Products are never deleted (orders and the warehouse journal
 * refer to them): they are hidden. Stock changes only through journaled operations with a reason.
 */
@Service
public class InventoryService {
    private static final Pattern SKU = Pattern.compile("^[A-Z0-9-]{3,30}$");
    private static final Pattern SUB = Pattern.compile("^[a-zA-Z0-9]{0,20}$");
    private static final Pattern SPEC_KEY = Pattern.compile("^[a-zA-Z0-9]{1,40}$");

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final CartItemRepository cart;
    private final FavoriteRepository favorites;
    private final PriceChangeRepository prices;
    private final StockMovementRepository movements;
    private final UserRepository users;
    private final StockService stock;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public InventoryService(ProductRepository products, CategoryRepository categories, CartItemRepository cart, FavoriteRepository favorites,
                            PriceChangeRepository prices, StockMovementRepository movements, UserRepository users, StockService stock,
                            NotificationService notifications, AuditService audit, Clock clock) {
        this.products = products;
        this.categories = categories;
        this.cart = cart;
        this.favorites = favorites;
        this.prices = prices;
        this.movements = movements;
        this.users = users;
        this.stock = stock;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public record ProductDraft(String category, String name, String description, String descriptionKk, String descriptionEn,
                               long price, int stock, int discount, String sku, String model, String subcategory, Long cost,
                               int warrantyMonths, int minStock, String image) {
    }

    private void validate(ProductDraft d) {
        String name = d.name() == null ? "" : d.name().trim();
        need(!name.isEmpty() && name.length() <= 120 && n(d.description()).length() <= 2000
                && n(d.descriptionKk()).length() <= 2000 && n(d.descriptionEn()).length() <= 2000
                && d.category() != null && categories.existsById(d.category())
                && d.price() > 0 && d.price() <= 100_000_000_00L
                && d.discount() >= 0 && d.discount() <= 100
                && n(d.model()).length() <= 120 && SUB.matcher(n(d.subcategory())).matches()
                && (d.cost() == null || (d.cost() >= 0 && d.cost() <= 10_000_000_000L))
                && d.warrantyMonths() >= 0 && d.warrantyMonths() <= 1200
                && d.minStock() >= 0 && d.minStock() <= 9999, "invalidProduct");
    }

    /** Creates a product; its opening stock is the first entry of the warehouse journal. */
    @Transactional
    public Long create(AuthUser admin, ProductDraft d, String reason) {
        validate(d);
        need(d.stock() >= 0 && d.stock() <= 99_999, "invalidProduct");
        String name = d.name().trim();
        need(!products.existsByNameIgnoreCase(name), "productExists");
        String sku = n(d.sku()).trim().toUpperCase(Locale.ROOT);
        if (!sku.isEmpty()) {
            need(SKU.matcher(sku).matches(), "invalidProduct");
            need(!products.existsBySku(sku), "skuTaken");
        }
        Product p = new Product();
        p.setSortOrder(products.maxSortOrder() + 1);
        apply(p, d);
        p.setSku(sku.isEmpty() ? null : sku);
        p.setStock(0);
        products.save(p);
        if (p.getSku() == null) p.setSku(String.format("TS-NEW-%04d", p.getId()));
        if (d.stock() > 0) {
            stock.move(new StockService.Move(p.getId(), d.stock(), 0, MovementKind.INITIAL, n(reason).isBlank() ? "newProduct" : reason, null, null, admin.id()));
        }
        audit.record(admin.id(), "productCreate", "product", p.getId(), null, snapshot(p), reason);
        return p.getId();
    }

    /**
     * Edits a product. Price and discount changes go to the price history and alert shoppers who
     * saved the product when it gets cheaper. Stock is not edited here: use adjustStock.
     */
    @Transactional
    public void update(AuthUser admin, Long id, ProductDraft d, String reason) {
        validate(d);
        Product p = products.findById(id).orElseThrow(() -> new BusinessException("unavailable"));
        String name = d.name().trim();
        need(!products.existsByNameIgnoreCaseAndIdNot(name, id), "productExists");
        String sku = n(d.sku()).trim().toUpperCase(Locale.ROOT);
        need(SKU.matcher(sku).matches(), "invalidProduct");
        need(!products.existsBySkuAndIdNot(sku, id), "skuTaken");
        Map<String, Object> before = snapshot(p);
        long oldSale = p.discountedPrice();
        long oldPrice = p.getPrice();
        int oldDiscount = p.getDiscount();
        Long oldCost = p.getCost();
        apply(p, d);
        p.setSku(sku);
        boolean priceChanged = oldPrice != p.getPrice() || oldDiscount != p.getDiscount() || !Objects.equals(oldCost, p.getCost());
        if (priceChanged) {
            PriceChange c = new PriceChange();
            c.setProductId(id);
            c.setOldPrice(oldPrice);
            c.setNewPrice(p.getPrice());
            c.setOldDiscount(oldDiscount);
            c.setNewDiscount(p.getDiscount());
            c.setOldCost(oldCost);
            c.setNewCost(p.getCost());
            c.setActorId(admin.id());
            c.setCreatedAt(clock.instant());
            prices.save(c);
            if (p.discountedPrice() < oldSale && p.isActive()) {
                for (Favorite f : favorites.findByProductId(id)) {
                    if (!f.getOwnerKey().startsWith("u:")) continue;
                    notifications.notify(Long.valueOf(f.getOwnerKey().substring(2)), "priceDrop", p.getName(),
                            NotificationService.route("product", id), "priceDrop:" + id + ":" + c.getId());
                }
            }
        }
        audit.record(admin.id(), priceChanged ? "priceChange" : "productEdit", "product", id, before, snapshot(p), reason);
    }

    private void apply(Product p, ProductDraft d) {
        p.setCategory(categories.findById(d.category()).orElseThrow(() -> new BusinessException("invalidProduct")));
        p.setName(d.name().trim());
        p.setDescription(n(d.description()).trim());
        p.setDescriptionKk(n(d.descriptionKk()).trim());
        p.setDescriptionEn(n(d.descriptionEn()).trim());
        p.setPrice(d.price());
        p.setDiscount(d.discount());
        p.setModel(n(d.model()).trim());
        p.setSubcategory(n(d.subcategory()));
        p.setCost(d.cost());
        p.setWarrantyMonths(d.warrantyMonths());
        p.setMinStock(d.minStock());
        if (d.image() != null && !d.image().isBlank()) p.setImage(d.image().replaceAll("^/img/products/", ""));
    }

    /** Hides or shows a product. A hidden product disappears from the storefront and from carts. */
    @Transactional
    public void setActive(AuthUser admin, Long id, boolean active, String reason) {
        Product p = products.findById(id).orElseThrow(() -> new BusinessException("unavailable"));
        if (p.isActive() == active) return;
        p.setActive(active);
        if (!active) cart.findAll().stream().filter(i -> i.getProduct().getId().equals(id)).forEach(cart::delete);
        audit.record(admin.id(), active ? "productShow" : "productHide", "product", id, !active, active, reason);
    }

    /** Replaces the specifications; keys of the category come first in display order. */
    @Transactional
    public void saveSpecs(AuthUser admin, Long id, Map<String, String> specs, List<String> order) {
        Product p = products.findById(id).orElseThrow(() -> new BusinessException("unavailable"));
        Map<String, String> clean = new LinkedHashMap<>();
        if (specs != null) specs.forEach((k, v) -> {
            if (k != null && v != null && !v.trim().isEmpty()) clean.put(k.trim(), v.trim());
        });
        need(clean.size() <= 40 && clean.entrySet().stream().allMatch(e -> SPEC_KEY.matcher(e.getKey()).matches() && e.getValue().length() <= 200), "invalidSpecs");
        Map<String, String> before = new LinkedHashMap<>();
        p.getSpecs().forEach(s -> before.put(s.getSpecKey(), s.getSpecValue()));
        p.getSpecs().clear();
        products.flush();
        List<String> keys = new ArrayList<>(clean.keySet());
        List<String> preferred = order == null ? List.of() : order;
        keys.sort(Comparator.comparingInt(k -> preferred.indexOf(k) < 0 ? 99 : preferred.indexOf(k)));
        int position = 0;
        for (String k : keys) {
            ProductSpec s = new ProductSpec();
            s.setProduct(p);
            s.setSpecKey(k);
            s.setSpecValue(clean.get(k));
            s.setSortOrder(position++);
            p.getSpecs().add(s);
        }
        audit.record(admin.id(), "specsChange", "product", id, before, clean, "");
    }

    public enum Operation { RECEIPT, WRITE_OFF, ADJUSTMENT, DEFECTIVE_WRITE_OFF;

        @com.fasterxml.jackson.annotation.JsonValue
        public String code() {
            return kz.techshop.common.Codes.camel(name());
        }
    }

    /** Manual stock operation. A reason is required and stock never goes negative. */
    @Transactional
    public void adjustStock(AuthUser admin, Long id, Operation op, int quantity, String reason) {
        need(reason != null && reason.trim().length() >= 3, "reasonRequired");
        need(op != null && quantity != 0 && Math.abs(quantity) <= 99_999, "invalidQuantity");
        need(op == Operation.ADJUSTMENT || quantity > 0, "invalidQuantity");
        Product p = products.findById(id).orElseThrow(() -> new BusinessException("unavailable"));
        Map<String, Integer> before = Map.of("stock", p.getStock(), "defective", p.getDefective());
        StockService.Move move = switch (op) {
            case RECEIPT -> new StockService.Move(id, quantity, 0, MovementKind.RECEIPT, reason, null, null, admin.id());
            case WRITE_OFF -> new StockService.Move(id, -quantity, 0, MovementKind.WRITE_OFF, reason, null, null, admin.id());
            case ADJUSTMENT -> new StockService.Move(id, quantity, 0, MovementKind.ADJUSTMENT, reason, null, null, admin.id());
            case DEFECTIVE_WRITE_OFF -> new StockService.Move(id, 0, -quantity, MovementKind.DEFECTIVE_WRITE_OFF, reason, null, null, admin.id());
        };
        StockMovement m = stock.move(move);
        audit.record(admin.id(), "stock:" + op.code(), "product", id, before,
                Map.of("stock", m.getStockAfter(), "defective", m.getDefectiveAfter()), reason);
    }

    public record MovementView(Long id, Long productId, String product, int delta, int defectiveDelta, MovementKind kind, String reason,
                               int stockAfter, int defectiveAfter, Long orderId, Long returnId, String actor, String at) {
    }

    @Transactional(readOnly = true)
    public List<MovementView> movements(Long productId, MovementKind kind) {
        Map<Long, String> names = new HashMap<>();
        products.findAll().forEach(p -> names.put(p.getId(), p.getName()));
        Map<Long, String> actors = new HashMap<>();
        users.findAll().forEach(u -> actors.put(u.getId(), u.getName()));
        List<StockMovement> list = productId == null ? movements.findTop200ByOrderByIdDesc() : movements.findTop200ByProductIdOrderByIdDesc(productId);
        return list.stream().filter(m -> kind == null || m.getKind() == kind)
                .map(m -> new MovementView(m.getId(), m.getProductId(), names.get(m.getProductId()), m.getDelta(), m.getDefectiveDelta(),
                        m.getKind(), m.getReason(), m.getStockAfter(), m.getDefectiveAfter(), m.getOrderId(), m.getReturnId(),
                        m.getActorId() == null ? null : actors.get(m.getActorId()), m.getCreatedAt().toString())).toList();
    }

    public record PriceView(Long id, long oldPrice, long newPrice, int oldDiscount, int newDiscount, Long oldCost, Long newCost, String at) {
    }

    @Transactional(readOnly = true)
    public List<PriceView> priceHistory(Long productId) {
        return prices.findByProductIdOrderByIdDesc(productId).stream()
                .map(c -> new PriceView(c.getId(), c.getOldPrice(), c.getNewPrice(), c.getOldDiscount(), c.getNewDiscount(),
                        c.getOldCost(), c.getNewCost(), c.getCreatedAt().toString())).toList();
    }

    private static Map<String, Object> snapshot(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getName());
        m.put("category", p.categoryCode());
        m.put("price", p.getPrice());
        m.put("discount", p.getDiscount());
        m.put("cost", p.getCost());
        m.put("sku", p.getSku());
        m.put("warranty", p.getWarrantyMonths());
        m.put("minStock", p.getMinStock());
        return m;
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
