package com.dineaura.menu.service;

import com.dineaura.menu.Category;

import java.util.List;

/**
 * WF3-2 (R003, R003a-c): Category lifecycle operations.
 */
public interface CategoryService {
    List<Category> list();

    Category create(String name, Boolean isActive);

    Category update(String id, String name, Boolean isActive);

    Category setActive(String id, boolean active);

    Category delete(String id);

    void deleteMany(List<String> rawIds);
}
