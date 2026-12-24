package com.dineaura.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface OrderRepository extends MongoRepository<Order, String> {
    List<Order> findByGuestSessionIdAndTableIdOrderByCreatedAtAsc(String guestSessionId, String tableId);

    List<Order> findByGuestSessionIdAndIsPaidFalse(String guestSessionId);

    /** Don chua thanh toan cua chi nhanh, cu nhat truoc (man nhan vien + man bep). */
    List<Order> findByBranchIdAndIsPaidFalseOrderByCreatedAtAsc(String branchId);

    /** Lich su don cua chi nhanh trong mot khoang thoi gian, moi nhat truoc. */
    /** Lich su co loc (BR4-20): lay ca ngay roi loc va phan trang trong bo nho. */
    List<Order> findAllByBranchIdAndCreatedAtBetweenOrderByCreatedAtDesc(String branchId, Instant from, Instant to);

    // Truy vấn lịch sử đơn của chi nhánh trong khoảng thời gian có phân trang, mới nhất trước
    Page<Order> findByBranchIdAndCreatedAtBetweenOrderByCreatedAtDesc(String branchId, Instant from, Instant to,
                                                                       Pageable pageable);
}
