package com.storagepulse.system;

import com.storagepulse.dispatch.domain.DispatchTask;
import com.storagepulse.shared.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demo/scenarios")
@RequiredArgsConstructor
public class DemoController {
    private final DemoService demo;

    @PostMapping("/order-burst")
    public Map<String, Object> burst(@Valid @RequestBody(required = false) BurstRequest request, HttpServletRequest servletRequest) {
        int count = request == null || request.count() == null ? 100 : request.count();
        List<DispatchTask> tasks = demo.orderBurst(count, trace(servletRequest));
        return Map.of("created", tasks.size(), "taskIds", tasks.stream().map(DispatchTask::getId).toList());
    }

    @PostMapping("/agv-fault")
    public Map<String, Object> fault(@RequestBody(required = false) FaultRequest request, HttpServletRequest servletRequest) {
        DispatchTask task = demo.fault(request == null ? null : request.agvId(), trace(servletRequest));
        return Map.of("accepted", true, "requeuedTaskId", task == null ? "" : String.valueOf(task.getId()));
    }

    private String trace(HttpServletRequest request) { return String.valueOf(request.getAttribute(TraceIdFilter.ATTRIBUTE)); }
    public record BurstRequest(@Min(1) @Max(100) Integer count) {}
    public record FaultRequest(Long agvId) {}
}
