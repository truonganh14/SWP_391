package com.dineaura.realtime;

/** Ten su kien Socket.IO - giu nguyen nhu backend Express cu (frontend dang lang nghe cac ten nay). */
public final class SocketEvents {
    private SocketEvents() {
    }

    // Client -> server (khach dong bo gio hang trong cung ban)
    public static final String ORDER_ITEM_CREATE = "order-item:create";
    public static final String ORDER_ITEM_UPDATE = "order-item:update";

    // Server -> client
    public static final String ORDER_ITEM_CREATED = "order-item:created";
    public static final String ORDER_ITEM_UPDATED = "order-item:updated";
    public static final String ORDER_ITEM_DELETED = "order-item:deleted";
    public static final String ORDER_CREATE = "order:create";
    public static final String ORDER_UPDATE = "order:update";
    public static final String ORDER_CONFIRM = "order:confirm";
    public static final String ORDER_CANCEL = "order:cancel";
    public static final String ORDER_STATUS = "order:status";
    public static final String ORDER_PAID = "order:paid";
    public static final String STAFF_CALL = "staff:call";
    /** Gio hang chung cua ban vua thay doi (payload = ca gio). */
    public static final String CART_UPDATED = "cart:updated";
    public static final String MENU_ITEM_SOLD_OUT = "menuItem:soldOut";
    public static final String SUBSCRIPTION_PURCHASED = "subscription:purchased";
    public static final String TASK_NOTIF_CREATED = "task-notif:created";
    public static final String TASK_NOTIF_TAKEN = "task-notif:taken";
}
