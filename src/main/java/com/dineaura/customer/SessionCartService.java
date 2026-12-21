package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Gio hang chung cua ban (UC-C01, task 8). Moi thay doi deu ghi xuong DB roi phat "cart:updated"
 * (ca gio) toi phong session:{sessionId}, nen khach vao sau / tai lai trang / mat ket noi van
 * thay dung gio. Khi dat mon, cac mon vua dat duoc tru khoi gio (xem removeOrdered).
 */
@Service
@RequiredArgsConstructor
public class SessionCartService {
    public static final int MAX_QUANTITY = 99;
    private static final int MAX_RETRIES = 5;

    private final SessionCartRepository cartRepository;
    private final GuestSessionRepository sessionRepository;
    private final CustomerMenuService menuService;
    private final RealtimeNotifier notifier;

    // Xem gio chung cua ban
    public Map<String, Object> get(GuestPrincipal guest) {
        GuestSession session = currentSession(guest);
        Map<String, Object> cart = view(cartRepository.findById(session.getId()).orElseGet(() -> empty(session.getId())));
        // May khach lo su kien chuyen ban thi biet ban hien tai tu day (BR4-30).
        cart.put("tableId", session.getTableId());
        return cart;
    }

    /** Cong them quantity cho mon (them moi neu chua co). */
    public Map<String, Object> add(GuestPrincipal guest, String menuItemId, Integer quantity) {
        GuestSession session = currentSession(guest);
        int delta = quantity == null ? 1 : quantity;
        MenuItemView item = requireOrderable(session, menuItemId);
        return mutate(session.getId(), guest.guestName(), cart -> {
            SessionCart.Line line = find(cart, menuItemId);
            int nextQty = Math.min(MAX_QUANTITY, (line == null ? 0 : line.getQuantity()) + delta);
            requireEnoughStock(item, nextQty);
            if (line == null) {
                line = newLine(menuItemId, guest.guestName());
                cart.getItems().add(line);
            }
            line.setQuantity(nextQty);
            line.setUpdatedAt(Instant.now());
        });
    }

    /** Dat so luong tuyet doi; 0 = bo mon khoi gio. */
    public Map<String, Object> setQuantity(GuestPrincipal guest, String menuItemId, int quantity) {
        GuestSession session = currentSession(guest);
        MenuItemView item = quantity > 0 ? requireOrderable(session, menuItemId) : null;
        if (item != null) {
            requireEnoughStock(item, quantity);
        }
        return mutate(session.getId(), guest.guestName(), cart -> {
            SessionCart.Line line = find(cart, menuItemId);
            if (quantity <= 0) {
                if (line != null) {
                    cart.getItems().remove(line);
                }
                return;
            }
            if (line == null) {
                line = newLine(menuItemId, guest.guestName());
                cart.getItems().add(line);
            }
            line.setQuantity(quantity);
            line.setUpdatedAt(Instant.now());
        });
    }

    // Huy ca gio chung
    public Map<String, Object> clear(GuestPrincipal guest) {
        GuestSession session = currentSession(guest);
        return mutate(session.getId(), guest.guestName(), cart -> cart.getItems().clear());
    }

    /**
     * Goi sau khi tao don: tru so luong vua dat khoi gio chung. Chi tru phan da dat, nen mon
     * khach khac vua them trong luc dat van con trong gio.
     */
    public void removeOrdered(String sessionId, String actor, Map<String, Integer> orderedQuantities) {
        if (orderedQuantities.isEmpty() || !cartRepository.existsById(sessionId)) {
            return;
        }
        mutate(sessionId, actor, cart -> cart.getItems().removeIf(line -> {
            Integer ordered = orderedQuantities.get(line.getMenuItemId());
            if (ordered == null) {
                return false;
            }
            line.setQuantity(line.getQuantity() - ordered);
            line.setUpdatedAt(Instant.now());
            return line.getQuantity() <= 0;
        }));
    }

    // ---------------------------------------------------------------- internals

    // Sua gio co khoa theo phien ban, tang version, phat cart:updated cho moi may cung ban
    private Map<String, Object> mutate(String sessionId, String actor, Consumer<SessionCart> change) {
        for (int attempt = 1; ; attempt++) {
            SessionCart cart = cartRepository.findById(sessionId).orElseGet(() -> empty(sessionId));
            change.accept(cart);
            cart.setUpdatedBy(actor);
            try {
                SessionCart saved = cartRepository.save(cart);
                Map<String, Object> view = view(saved);
                notifier.emit(SocketEvents.CART_UPDATED, view, SocketRooms.session(sessionId));
                return view;
            } catch (OptimisticLockingFailureException | DuplicateKeyException e) {
                // Khach khac vua sua gio: doc lai ban moi nhat va ap dung lai thay doi.
                if (attempt >= MAX_RETRIES) {
                    throw ApiException.conflict("CART_CONFLICT", "Cart is being updated, please try again");
                }
            }
        }
    }

    // Mon phai con ban (khong het mon) moi them vao gio
    private MenuItemView requireOrderable(GuestSession session, String menuItemId) {
        MenuItemView item = menuService
                .branchMenu(session.getRestaurantId(), session.getBranchId(), true, CustomerMenuService.Filter.NONE)
                .stream().filter(m -> m.id().equals(menuItemId)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("MENU_ITEM_NOT_FOUND", "Menu item not found"));
        if (item.isSoldOut() || item.quotaExhausted() || menuService.soldOutToday(session.getBranchId()).contains(item.id())) {
            throw ApiException.badRequest("MENU_ITEM_SOLD_OUT", "Menu item " + item.name() + " is sold out");
        }
        return item;
    }

    // Chan them gio vuot so suat con lai
    private static void requireEnoughStock(MenuItemView item, int requestedQuantity) {
        if (item.remainingServings() != null && requestedQuantity > item.remainingServings()) {
            throw ApiException.badRequest(
                    "MENU_ITEM_INSUFFICIENT_STOCK",
                    "Món " + item.name() + " chỉ còn " + item.remainingServings() + " suất.");
        }
    }

    // Lay phien ban dang mo cua khach
    private GuestSession currentSession(GuestPrincipal guest) {
        return sessionRepository.findById(guest.sessionId())
                .filter(GuestSession::open)
                .orElseThrow(() -> ApiException.notFound("TABLE_NOT_FOUND", CustomerService.INVALID_TABLE_MESSAGE));
    }

    // Gio trong cua phien ban
    private static SessionCart empty(String sessionId) {
        SessionCart cart = new SessionCart();
        cart.setId(sessionId);
        return cart;
    }

    // Tim dong mon trong gio
    private static SessionCart.Line find(SessionCart cart, String menuItemId) {
        return cart.getItems().stream().filter(l -> menuItemId.equals(l.getMenuItemId())).findFirst().orElse(null);
    }

    // Tao dong mon moi trong gio
    private static SessionCart.Line newLine(String menuItemId, String addedBy) {
        SessionCart.Line line = new SessionCart.Line();
        line.setMenuItemId(menuItemId);
        line.setAddedBy(addedBy);
        return line;
    }

    // Du lieu gio tra ve app khach
    private static Map<String, Object> view(SessionCart cart) {
        List<Map<String, Object>> items = new ArrayList<>();
        int total = 0;
        for (SessionCart.Line line : cart.getItems()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("menuItemId", line.getMenuItemId());
            m.put("quantity", line.getQuantity());
            m.put("addedBy", line.getAddedBy());
            m.put("updatedAt", line.getUpdatedAt());
            items.add(m);
            total += line.getQuantity();
        }
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("sessionId", cart.getId());
        v.put("version", cart.getVersion() == null ? 0 : cart.getVersion());
        v.put("items", items);
        v.put("totalQuantity", total);
        v.put("updatedBy", cart.getUpdatedBy());
        v.put("updatedAt", cart.getUpdatedAt());
        return v;
    }
}
