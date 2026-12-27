package com.labbooking.statistics;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {
    private final StatisticsService service;

    public StatisticsController(StatisticsService service) {
        this.service = service;
    }

    @GetMapping("/equipment-utilization")
    public ApiResponse<Map<String, Object>> equipment(@RequestParam String startDate,
                                                      @RequestParam String endDate,
                                                      @RequestParam(required = false) Long equipmentId,
                                                      @RequestParam(required = false) Long labId,
                                                      @RequestParam(required = false) String sortBy,
                                                      @RequestParam(required = false) String order) {
        return ApiResponse.ok(service.equipmentUtilization(AuthContext.require(), startDate, endDate, equipmentId, labId, sortBy, order));
    }

    @GetMapping("/consumable-consumption")
    public ApiResponse<Map<String, Object>> consumable(@RequestParam String startDate,
                                                       @RequestParam String endDate,
                                                       @RequestParam(required = false) Long consumableId,
                                                       @RequestParam(required = false) Long categoryId,
                                                       @RequestParam(required = false) String groupBy,
                                                       @RequestParam(required = false) String sortBy,
                                                       @RequestParam(required = false) String order) {
        return ApiResponse.ok(service.consumableConsumption(AuthContext.require(), startDate, endDate, consumableId, categoryId, groupBy, sortBy, order));
    }
}
