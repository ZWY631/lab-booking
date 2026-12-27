package com.labbooking.stock;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/stock")
public class StockController {
    private final StockService service;

    public StockController(StockService service) {
        this.service = service;
    }

    @PostMapping("/in")
    public ResponseEntity<ApiResponse<Map<String, Object>>> in(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.stockIn(AuthContext.require(), body)));
    }

    @PostMapping("/out")
    public ResponseEntity<ApiResponse<Map<String, Object>>> out(@RequestBody Map<String, Object> body) {
        Map<String, Object> data = service.stockOut(AuthContext.require(), body);
        String msg = Boolean.TRUE.equals(data.get("warning")) ? "出库成功，该耗材库存已达到预警阈值" : "成功";
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(msg, data));
    }

    @PostMapping("/transactions/{id}/reverse")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reverse(@PathVariable long id, @RequestBody Map<String, Object> body) {
        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.reverse(AuthContext.require(), id, reason)));
    }

    @GetMapping("/transactions")
    public ApiResponse<PageResult<Map<String, Object>>> txns(@RequestParam(required = false) Long consumableId,
                                                             @RequestParam(required = false) String txnType,
                                                             @RequestParam(required = false) Long receiverId,
                                                             @RequestParam(required = false) String startDate,
                                                             @RequestParam(required = false) String endDate,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.pageTxns(AuthContext.require(), consumableId, txnType, receiverId, startDate, endDate, page, size));
    }

    @GetMapping("/transactions/mine")
    public ApiResponse<PageResult<Map<String, Object>>> mine(@RequestParam(required = false) Long consumableId,
                                                             @RequestParam(required = false) String startDate,
                                                             @RequestParam(required = false) String endDate,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.mineTxns(AuthContext.require(), consumableId, startDate, endDate, page, size));
    }

    @GetMapping("/warnings")
    public ApiResponse<PageResult<Map<String, Object>>> warnings(@RequestParam(required = false) String keyword,
                                                                 @RequestParam(required = false) Integer page,
                                                                 @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.warnings(AuthContext.require(), keyword, page, size));
    }

    @GetMapping("/alerts")
    public ApiResponse<PageResult<Map<String, Object>>> alerts(@RequestParam(required = false) Long consumableId,
                                                               @RequestParam(required = false) String status,
                                                               @RequestParam(required = false) Integer page,
                                                               @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.alerts(AuthContext.require(), consumableId, status, page, size));
    }
}
