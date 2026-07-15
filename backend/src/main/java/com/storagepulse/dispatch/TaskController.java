package com.storagepulse.dispatch;

import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.shared.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {
    private final DispatchService service;

    @GetMapping public List<DispatchTask> list() { return service.list(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DispatchTask create(@Valid @RequestBody TaskRequest request, HttpServletRequest servletRequest) {
        return service.create(new DispatchService.TaskCommand(request.shelfId(), request.stationId(), request.skuId(),
                request.quantity(), request.priority()), traceId(servletRequest));
    }

    @PostMapping("/{id}/cancel") public DispatchTask cancel(@PathVariable Long id) { return service.cancel(id); }

    private String traceId(HttpServletRequest request) { return String.valueOf(request.getAttribute(TraceIdFilter.ATTRIBUTE)); }

    public record TaskRequest(@NotNull Long shelfId, @NotNull Long stationId, Long skuId,
                              @NotNull @Min(1) @Max(100) Integer quantity,
                              @NotNull @Min(1) @Max(10) Integer priority) {}
}
