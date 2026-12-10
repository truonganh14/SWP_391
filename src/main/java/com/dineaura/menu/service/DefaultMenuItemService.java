package com.dineaura.menu.service;

import com.dineaura.common.PageResult;
import com.dineaura.menu.dto.CreateDefaultMenuItemRequest;
import com.dineaura.menu.dto.DefaultMenuItemFilter;
import com.dineaura.menu.dto.DefaultMenuItemResponse;
import com.dineaura.menu.dto.UpdateDefaultMenuItemRequest;

import java.util.List;

/**
 * WF3-3 (R002, R002a-c, BR-17): Default menu item management operations.
 */
public interface DefaultMenuItemService {
    PageResult<DefaultMenuItemResponse> list(DefaultMenuItemFilter filter);

    DefaultMenuItemResponse getById(String id);

    DefaultMenuItemResponse create(CreateDefaultMenuItemRequest request);

    DefaultMenuItemResponse update(String id, UpdateDefaultMenuItemRequest request);

    void setActive(String id, boolean active);

    void delete(String id);

    void deleteMany(List<String> rawIds);
}
