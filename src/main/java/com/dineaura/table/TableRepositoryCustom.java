package com.dineaura.table;

import com.dineaura.common.BulkChange;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.room.Room;
import org.springframework.data.mongodb.core.query.Update;

import java.util.Collection;
import java.util.List;

interface TableRepositoryCustom {
    List<Table> list(TenantContext tenant, Collection<String> branchIds, Collection<String> roomIds);

    Table update(Table table, Update update);

    BulkChange move(Room destination, List<String> ids);

    BulkChange deactivate(TenantContext tenant, List<String> branchIds, List<String> ids);
}
