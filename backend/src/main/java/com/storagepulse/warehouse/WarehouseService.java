package com.storagepulse.warehouse;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.dispatch.mapper.DispatchTaskMapper;
import com.storagepulse.alert.domain.Alert;
import com.storagepulse.alert.mapper.AlertMapper;
import com.storagepulse.shared.BusinessException;
import com.storagepulse.warehouse.domain.*;
import com.storagepulse.warehouse.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class WarehouseService {
    private static final Set<String> ACTIVE_TASKS = Set.of("PENDING", "REQUEUED", "ASSIGNED", "RUNNING");
    private final AgvMapper agvs;
    private final ShelfMapper shelves;
    private final SkuMapper skus;
    private final InventoryMapper inventory;
    private final WarehouseStationMapper stations;
    private final DispatchTaskMapper tasks;
    private final AlertMapper alerts;

    public List<Agv> agvs() { return agvs.selectList(new LambdaQueryWrapper<Agv>().orderByAsc(Agv::getCode)); }
    public List<Shelf> shelves() { return shelves.selectList(new LambdaQueryWrapper<Shelf>().orderByAsc(Shelf::getCode)); }
    public List<Sku> skus() { return skus.selectList(new LambdaQueryWrapper<Sku>().orderByAsc(Sku::getCode)); }
    public List<WarehouseStation> stations() { return stations.selectList(new LambdaQueryWrapper<WarehouseStation>().orderByAsc(WarehouseStation::getCode)); }
    public List<Inventory> inventory(Long shelfId) { return inventory.selectList(new LambdaQueryWrapper<Inventory>().eq(Inventory::getShelfId, shelfId)); }

    @Transactional
    public Agv createAgv(AgvCommand command) {
        requireAgvCodeAvailable(command.code(), null);
        Agv agv = new Agv();
        apply(agv, command);
        agv.setStatus("IDLE");
        agv.setVersion(0L);
        agv.setCreatedAt(LocalDateTime.now());
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.insert(agv);
        return agv;
    }

    @Transactional
    public Agv updateAgv(Long id, AgvCommand command) {
        Agv agv = requireAgv(id);
        if (!Set.of("IDLE", "FAULT", "OFFLINE").contains(agv.getStatus()))
            throw BusinessException.conflict("运行中的 AGV 不能编辑");
        requireAgvCodeAvailable(command.code(), id);
        apply(agv, command);
        agv.setUpdatedAt(LocalDateTime.now());
        agvs.updateById(agv);
        return agv;
    }

    @Transactional
    public void deleteAgv(Long id) {
        Agv agv = requireAgv(id);
        long active = tasks.selectCount(new LambdaQueryWrapper<DispatchTask>()
                .eq(DispatchTask::getAssignedAgvId, id).in(DispatchTask::getStatus, ACTIVE_TASKS));
        if (active > 0 || !Set.of("IDLE", "FAULT", "OFFLINE").contains(agv.getStatus()))
            throw BusinessException.conflict("AGV 存在活动任务，不能删除");
        long history = tasks.selectCount(new LambdaQueryWrapper<DispatchTask>().eq(DispatchTask::getAssignedAgvId, id));
        if (history > 0) throw BusinessException.conflict("AGV 已有关联历史任务，请将其禁用而不是删除");
        long alertHistory = alerts.selectCount(new LambdaQueryWrapper<Alert>().eq(Alert::getAgvId, id));
        if (alertHistory > 0) throw BusinessException.conflict("AGV 已有关联告警记录，请将其禁用而不是删除");
        agvs.deleteById(id);
    }

    @Transactional
    public Shelf createShelf(ShelfCommand command) {
        requireShelfCodeAvailable(command.code(), null);
        Shelf shelf = new Shelf();
        apply(shelf, command);
        shelf.setCreatedAt(LocalDateTime.now());
        shelf.setUpdatedAt(LocalDateTime.now());
        shelves.insert(shelf);
        return shelf;
    }

    @Transactional
    public Shelf updateShelf(Long id, ShelfCommand command) {
        Shelf shelf = requireShelf(id);
        long active = tasks.selectCount(new LambdaQueryWrapper<DispatchTask>()
                .eq(DispatchTask::getShelfId, id).in(DispatchTask::getStatus, ACTIVE_TASKS));
        if (active > 0 && (!shelf.getGridX().equals(command.gridX()) || !shelf.getGridY().equals(command.gridY())))
            throw BusinessException.conflict("货架存在活动任务，不能移动");
        requireShelfCodeAvailable(command.code(), id);
        apply(shelf, command);
        shelf.setUpdatedAt(LocalDateTime.now());
        shelves.updateById(shelf);
        return shelf;
    }

    @Transactional
    public void deleteShelf(Long id) {
        requireShelf(id);
        long stock = inventory.selectList(new LambdaQueryWrapper<Inventory>().eq(Inventory::getShelfId, id))
                .stream().mapToLong(item -> item.getQuantity() + item.getReservedQuantity()).sum();
        long active = tasks.selectCount(new LambdaQueryWrapper<DispatchTask>()
                .eq(DispatchTask::getShelfId, id).in(DispatchTask::getStatus, ACTIVE_TASKS));
        if (stock > 0) throw BusinessException.conflict("货架仍有库存，不能删除");
        if (active > 0) throw BusinessException.conflict("货架存在活动任务，不能删除");
        long history = tasks.selectCount(new LambdaQueryWrapper<DispatchTask>().eq(DispatchTask::getShelfId, id));
        if (history > 0) throw BusinessException.conflict("货架已有关联历史任务，请将其禁用而不是删除");
        inventory.delete(new LambdaQueryWrapper<Inventory>().eq(Inventory::getShelfId, id));
        shelves.deleteById(id);
    }

    @Transactional
    public Inventory upsertInventory(Long shelfId, InventoryCommand command) {
        requireShelf(shelfId);
        if (skus.selectById(command.skuId()) == null) throw BusinessException.notFound("SKU 不存在");
        Inventory item = inventory.selectOne(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getShelfId, shelfId).eq(Inventory::getSkuId, command.skuId()));
        if (item == null) {
            item = new Inventory();
            item.setShelfId(shelfId);
            item.setSkuId(command.skuId());
            item.setReservedQuantity(0);
            item.setQuantity(command.quantity());
            item.setUpdatedAt(LocalDateTime.now());
            inventory.insert(item);
        } else {
            // Check against the database's current reservation in the UPDATE itself. A
            // read-then-update of the complete entity can otherwise overwrite a reserve
            // that commits between selectOne and updateById.
            if (inventory.updateQuantityAtLeastReserved(item.getId(), command.quantity()) != 1)
                throw BusinessException.conflict("库存不能低于已预留数量");
            item = inventory.selectById(item.getId());
        }
        return item;
    }

    public Agv requireAgv(Long id) {
        Agv value = agvs.selectById(id);
        if (value == null) throw BusinessException.notFound("AGV 不存在");
        return value;
    }
    public Shelf requireShelf(Long id) {
        Shelf value = shelves.selectById(id);
        if (value == null) throw BusinessException.notFound("货架不存在");
        return value;
    }

    private void requireAgvCodeAvailable(String code, Long exceptId) {
        Agv found = agvs.selectOne(new LambdaQueryWrapper<Agv>().eq(Agv::getCode, code));
        if (found != null && !found.getId().equals(exceptId)) throw BusinessException.conflict("AGV 编码已存在");
    }
    private void requireShelfCodeAvailable(String code, Long exceptId) {
        Shelf found = shelves.selectOne(new LambdaQueryWrapper<Shelf>().eq(Shelf::getCode, code));
        if (found != null && !found.getId().equals(exceptId)) throw BusinessException.conflict("货架编码已存在");
    }
    private void apply(Agv agv, AgvCommand c) {
        agv.setCode(c.code()); agv.setName(c.name()); agv.setGridX(c.gridX()); agv.setGridY(c.gridY());
        agv.setBatteryLevel(c.batteryLevel()); agv.setEnabled(c.enabled());
    }
    private void apply(Shelf shelf, ShelfCommand c) {
        shelf.setCode(c.code()); shelf.setName(c.name()); shelf.setZoneCode(c.zoneCode());
        shelf.setGridX(c.gridX()); shelf.setGridY(c.gridY()); shelf.setCapacity(c.capacity()); shelf.setEnabled(c.enabled());
    }

    public record AgvCommand(String code, String name, Integer gridX, Integer gridY, Integer batteryLevel, Boolean enabled) {}
    public record ShelfCommand(String code, String name, String zoneCode, Integer gridX, Integer gridY, Integer capacity, Boolean enabled) {}
    public record InventoryCommand(Long skuId, Integer quantity) {}
}
