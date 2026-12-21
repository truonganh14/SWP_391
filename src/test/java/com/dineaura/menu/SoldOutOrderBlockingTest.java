package com.dineaura.menu;

import com.dineaura.common.ApiException;
import com.dineaura.customer.BranchOpenCheck;
import com.dineaura.customer.CustomerMenuService;
import com.dineaura.customer.CustomerOrderService;
import com.dineaura.customer.CustomerService;
import com.dineaura.customer.GuestPrincipal;
import com.dineaura.customer.GuestRepository;
import com.dineaura.customer.GuestSession;
import com.dineaura.customer.GuestSessionRepository;
import com.dineaura.customer.SessionCart;
import com.dineaura.customer.SessionCartRepository;
import com.dineaura.customer.SessionCartService;
import com.dineaura.customer.dto.CreateOrderRequest;
import com.dineaura.customer.dto.MenuItemView;
import com.dineaura.menu.dto.MenuFilter;
import com.dineaura.menu.service.impl.MenuAvailabilityServiceImpl;
import com.dineaura.order.OrderEvents;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.table.TableRepository;
import com.dineaura.table.TableStatusService;
import com.dineaura.tasknotif.TaskNotifService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T301 (BR3-7, BR3-8): Verifies sold-out items stay visible on customer menu
 * while adding to shared cart and placing orders are both rejected with MENU_ITEM_SOLD_OUT.
 */
@ExtendWith(MockitoExtension.class)
class SoldOutOrderBlockingTest {
    @Mock RestaurantRepository restaurantRepository;
    @Mock DefaultMenuItemRepository defaultMenuItemRepository;
    @Mock BranchMenuItemRepository branchMenuItemRepository;
    @Mock BranchMenuItemSoldOutRepository soldOutRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock SessionCartRepository cartRepository;
    @Mock GuestSessionRepository sessionRepository;
    @Mock RealtimeNotifier notifier;
    @Mock BranchOpenCheck customerGuard;
    @Mock CustomerService customerService;
    @Mock GuestRepository guestRepository;
    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock TableRepository tableRepository;
    @Mock TableStatusService tableStatusService;
    @Mock TaskNotifService taskNotifService;
    @Mock OrderEvents orderEvents;
    @Mock PaymentRepository paymentRepository;

    private MenuAvailabilityServiceImpl availabilityService;
    private CustomerMenuService customerMenuService;
    private SessionCartService sessionCartService;
    private CustomerOrderService customerOrderService;

    private static final String REST_ID = "65f000000000000000000001";
    private static final String BRANCH_ID = "65f000000000000000000002";
    private static final String TABLE_ID = "65f000000000000000000003";
    private static final String SESSION_ID = "65f000000000000000000004";
    private static final String CAT_ID = "65f000000000000000000010";
    private static final String SOLD_OUT_ITEM_ID = "65f000000000000000000020";
    private static final String AVAILABLE_ITEM_ID = "65f000000000000000000021";

    private GuestPrincipal guest;
    private GuestSession openSession;

    @BeforeEach
    void setUp() {
        availabilityService = new MenuAvailabilityServiceImpl(
                restaurantRepository, defaultMenuItemRepository, branchMenuItemRepository,
                soldOutRepository, categoryRepository);
        customerMenuService = new CustomerMenuService(availabilityService, org.mockito.Mockito.mock(com.dineaura.inventory.InventoryService.class));
        sessionCartService = new SessionCartService(cartRepository, sessionRepository, customerMenuService, notifier);
        customerOrderService = new CustomerOrderService(
                customerGuard, customerService, customerMenuService, sessionRepository, guestRepository,
                orderRepository, orderItemRepository, tableRepository, taskNotifService, orderEvents,
                new ObjectMapper(), sessionCartService, paymentRepository, tableStatusService,
                org.mockito.Mockito.mock(com.dineaura.inventory.InventoryService.class),
                org.mockito.Mockito.mock(com.dineaura.order.OrderStockService.class));

        guest = new GuestPrincipal("guest-1", "Minh", SESSION_ID, false);
        openSession = new GuestSession();
        openSession.setId(SESSION_ID);
        openSession.setRestaurantId(REST_ID);
        openSession.setBranchId(BRANCH_ID);
        openSession.setTableId(TABLE_ID);

        Restaurant restaurant = new Restaurant();
        restaurant.setId(REST_ID);

        Category activeCategory = new Category();
        activeCategory.setId(CAT_ID);
        activeCategory.setName("Món chính");
        activeCategory.setIsActive(true);

        DefaultMenuItem soldOutDish = new DefaultMenuItem();
        soldOutDish.setId(SOLD_OUT_ITEM_ID);
        soldOutDish.setRestaurantId(REST_ID);
        soldOutDish.setCategoryId(CAT_ID);
        soldOutDish.setName("Phở bò đặc biệt");
        soldOutDish.setBasePrice(65000d);

        DefaultMenuItem availableDish = new DefaultMenuItem();
        availableDish.setId(AVAILABLE_ITEM_ID);
        availableDish.setRestaurantId(REST_ID);
        availableDish.setCategoryId(CAT_ID);
        availableDish.setName("Bún chả Hà Nội");
        availableDish.setBasePrice(55000d);

        BranchMenuItemSoldOut soldOutToday = new BranchMenuItemSoldOut();
        soldOutToday.setBranchId(BRANCH_ID);
        soldOutToday.setDefaultMenuItemId(SOLD_OUT_ITEM_ID);
        soldOutToday.setIsSoldOut(true);

        BranchMenuItem assignedSoldOut = new BranchMenuItem();
        assignedSoldOut.setRestaurantId(REST_ID);
        assignedSoldOut.setBranchId(BRANCH_ID);
        assignedSoldOut.setDefaultMenuItemId(SOLD_OUT_ITEM_ID);
        assignedSoldOut.setHidden(false);

        BranchMenuItem assignedAvailable = new BranchMenuItem();
        assignedAvailable.setRestaurantId(REST_ID);
        assignedAvailable.setBranchId(BRANCH_ID);
        assignedAvailable.setDefaultMenuItemId(AVAILABLE_ITEM_ID);
        assignedAvailable.setHidden(false);

        lenient().when(restaurantRepository.findById(REST_ID)).thenReturn(Optional.of(restaurant));
        lenient().when(defaultMenuItemRepository.findByRestaurantIdAndIsActiveTrueAndIsDeletedNot(REST_ID, true))
                .thenReturn(List.of(soldOutDish, availableDish));
        lenient().when(branchMenuItemRepository.findByBranchId(BRANCH_ID))
                .thenReturn(List.of(assignedSoldOut, assignedAvailable));
        lenient().when(soldOutRepository.findSoldOutBetween(any(ObjectId.class), any(), any()))
                .thenReturn(List.of(soldOutToday));
        lenient().when(categoryRepository.findAllById(any())).thenReturn(List.of(activeCategory));
        lenient().when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(openSession));
    }

    @Test
    void customerMenuStillDisplaysSoldOutItemWithSoldOutFlag_BR3_7() {
        List<MenuItemView> menu = availabilityService.branchMenu(REST_ID, BRANCH_ID, true, MenuFilter.NONE);

        assertThat(menu).hasSize(2);
        MenuItemView soldOutView = menu.stream()
                .filter(i -> SOLD_OUT_ITEM_ID.equals(i.id()))
                .findFirst()
                .orElseThrow();
        MenuItemView availableView = menu.stream()
                .filter(i -> AVAILABLE_ITEM_ID.equals(i.id()))
                .findFirst()
                .orElseThrow();

        assertThat(soldOutView.isSoldOut()).isTrue();
        assertThat(availableView.isSoldOut()).isFalse();
    }

    @Test
    void addToSharedCartRejectsSoldOutItemWithMenuItemSoldOut_BR3_8() {
        assertThatThrownBy(() -> sessionCartService.add(guest, SOLD_OUT_ITEM_ID, 1))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("MENU_ITEM_SOLD_OUT");

        verify(cartRepository, never()).save(any());
    }

    @Test
    void setCartQuantityRejectsPositiveQtyForSoldOutItemButAllowsRemoval_BR3_8() {
        assertThatThrownBy(() -> sessionCartService.setQuantity(guest, SOLD_OUT_ITEM_ID, 2))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("MENU_ITEM_SOLD_OUT");
        verify(cartRepository, never()).save(any());

        SessionCart existingCart = new SessionCart();
        existingCart.setId(SESSION_ID);
        SessionCart.Line line = new SessionCart.Line();
        line.setMenuItemId(SOLD_OUT_ITEM_ID);
        line.setQuantity(1);
        line.setAddedBy("Minh");
        existingCart.setItems(new ArrayList<>(List.of(line)));

        when(cartRepository.findById(SESSION_ID)).thenReturn(Optional.of(existingCart));
        when(cartRepository.save(any(SessionCart.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = sessionCartService.setQuantity(guest, SOLD_OUT_ITEM_ID, 0);
        assertThat(result.get("totalQuantity")).isEqualTo(0);
    }

    @Test
    void placeOrderRejectsSoldOutItemWithMenuItemSoldOut_BR3_8() {
        when(paymentRepository.existsBySessionIdAndPaymentSuccessTrue(SESSION_ID)).thenReturn(false);

        CreateOrderRequest req = new CreateOrderRequest(
                TABLE_ID,
                "Ít hành",
                List.of(new CreateOrderRequest.Item(SOLD_OUT_ITEM_ID, 1, null, "Minh"))
        );

        assertThatThrownBy(() -> customerOrderService.create(guest, REST_ID, BRANCH_ID, req))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("MENU_ITEM_SOLD_OUT");

        verify(orderRepository, never()).save(any());
        verify(orderItemRepository, never()).saveAll(any());
    }

    @Test
    void checkOrderableItemRejectsSoldOutAndAllowsAvailableItem_BR3_8() {
        assertThatThrownBy(() -> availabilityService.checkOrderableItem(REST_ID, BRANCH_ID, SOLD_OUT_ITEM_ID))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo("MENU_ITEM_SOLD_OUT");

        MenuItemView orderable = availabilityService.checkOrderableItem(REST_ID, BRANCH_ID, AVAILABLE_ITEM_ID);
        assertThat(orderable.id()).isEqualTo(AVAILABLE_ITEM_ID);
        assertThat(orderable.isSoldOut()).isFalse();
    }
}
