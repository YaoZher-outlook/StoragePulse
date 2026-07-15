package com.storagepulse.warehouse;

import com.storagepulse.dispatch.DispatchService;
import com.storagepulse.warehouse.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WarehouseController {
    private final WarehouseService service;
    private final DispatchService dispatch;

    @GetMapping("/agvs") public List<Agv> agvs() { return service.agvs(); }
    @PostMapping("/agvs") @ResponseStatus(HttpStatus.CREATED)
    public Agv createAgv(@Valid @RequestBody AgvRequest request) { return service.createAgv(request.command()); }
    @PutMapping("/agvs/{id}") public Agv updateAgv(@PathVariable Long id, @Valid @RequestBody AgvRequest request) { return service.updateAgv(id, request.command()); }
    @DeleteMapping("/agvs/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteAgv(@PathVariable Long id) { service.deleteAgv(id); }
    @PostMapping("/agvs/{id}/recover")
    public Agv recover(@PathVariable Long id, jakarta.servlet.http.HttpServletRequest request) {
        return dispatch.recoverAgv(id, String.valueOf(request.getAttribute(com.storagepulse.shared.TraceIdFilter.ATTRIBUTE)));
    }

    @GetMapping("/shelves") public List<Shelf> shelves() { return service.shelves(); }
    @PostMapping("/shelves") @ResponseStatus(HttpStatus.CREATED)
    public Shelf createShelf(@Valid @RequestBody ShelfRequest request) { return service.createShelf(request.command()); }
    @PutMapping("/shelves/{id}") public Shelf updateShelf(@PathVariable Long id, @Valid @RequestBody ShelfRequest request) { return service.updateShelf(id, request.command()); }
    @DeleteMapping("/shelves/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteShelf(@PathVariable Long id) { service.deleteShelf(id); }
    @GetMapping("/shelves/{id}/inventory") public List<Inventory> inventory(@PathVariable Long id) { service.requireShelf(id); return service.inventory(id); }
    @PutMapping("/shelves/{id}/inventory") public Inventory inventory(@PathVariable Long id, @Valid @RequestBody InventoryRequest request) { return service.upsertInventory(id, request.command()); }

    @GetMapping("/skus") public List<Sku> skus() { return service.skus(); }
    @GetMapping("/stations") public List<WarehouseStation> stations() { return service.stations(); }

    public record AgvRequest(@NotBlank String code, @NotBlank String name,
                             @NotNull @Min(0) @Max(31) Integer gridX, @NotNull @Min(0) @Max(21) Integer gridY,
                             @NotNull @Min(0) @Max(100) Integer batteryLevel, @NotNull Boolean enabled) {
        WarehouseService.AgvCommand command() { return new WarehouseService.AgvCommand(code, name, gridX, gridY, batteryLevel, enabled); }
    }
    public record ShelfRequest(@NotBlank String code, @NotBlank String name, @NotBlank String zoneCode,
                               @NotNull @Min(0) @Max(31) Integer gridX, @NotNull @Min(0) @Max(21) Integer gridY,
                               @NotNull @Min(1) Integer capacity, @NotNull Boolean enabled) {
        WarehouseService.ShelfCommand command() { return new WarehouseService.ShelfCommand(code, name, zoneCode, gridX, gridY, capacity, enabled); }
    }
    public record InventoryRequest(@NotNull Long skuId, @NotNull @Min(0) Integer quantity) {
        WarehouseService.InventoryCommand command() { return new WarehouseService.InventoryCommand(skuId, quantity); }
    }
}
