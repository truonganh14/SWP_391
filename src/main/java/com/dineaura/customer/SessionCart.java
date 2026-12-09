package com.dineaura.customer;

import com.dineaura.common.BaseDocument;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Gio hang chung cua mot phien ngoi ban (_id = sessionId). Moi khach cung ban them / sua mon
 * vao cung mot gio; server la nguon su that va phat "cart:updated" cho ca ban.
 * version (optimistic lock) chong mat cap nhat khi nhieu khach sua cung luc.
 */
@Getter
@Setter
@Document("sessioncarts")
public class SessionCart extends BaseDocument {
    @Version
    private Long version;

    private List<Line> items = new ArrayList<>();

    /** Ten khach thay doi gio gan nhat. */
    private String updatedBy;

    @Getter
    @Setter
    public static class Line {
        private String menuItemId;
        private int quantity;
        /** Ten khach them mon nay lan dau. */
        private String addedBy;
        private Instant updatedAt;
    }
}
