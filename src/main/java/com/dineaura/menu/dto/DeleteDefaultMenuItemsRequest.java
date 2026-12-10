package com.dineaura.menu.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record DeleteDefaultMenuItemsRequest(@NotEmpty List<String> ids) {
}
