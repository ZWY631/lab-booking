package com.labbooking.stock;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class StockService {
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public StockService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    @Transactional
    public Map<String, Object> stockIn(LoginUser user, Map<String, Object> body) {
        authService.requireAdmin(user);
        long consumableId = reqLong(body, "consumableId");
        BigDecimal quantity = parseQty(body.get("quantity"));
        String source = opt(body, "source");
        String remark = opt(body, "remark");
        ensureConsumableActive(consumableId);
        String txnNo = nextTxnNo("IN");
        try {
            jdbc.update("CALL sp_stock_in(?, ?, ?, ?, ?, ?, @after)", txnNo, consumableId, quantity, user.getId(), source, remark);
        } catch (DataAccessException ex) {
            throw mapStockError(ex, consumableId, false);
        }
        return resultOfLatest(txnNo);
    }

    @Transactional
    public Map<String, Object> stockOut(LoginUser user, Map<String, Object> body) {
        authService.requireAdmin(user);
        long consumableId = reqLong(body, "consumableId");
        BigDecimal quantity = parseQty(body.get("quantity"));
        Object receiverObj = body.get("receiverId");
        if (receiverObj == null || String.valueOf(receiverObj).isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "请选择领用人");
        }
        long receiverId = Long.parseLong(String.valueOf(receiverObj));
        Map<String, Object> receiver = findUser(receiverId);
        if (receiver == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "领用人不存在");
        String role = String.valueOf(receiver.get("role_code"));
        if (!"STUDENT".equals(role) && !"TEACHER".equals(role)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RECEIVER_ROLE, "领用人须为学生或教师");
        }
        String purpose = opt(body, "purpose");
        Long reservationId = longOrNull(body.get("reservationId"));
        if (reservationId != null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE id = ?", Integer.class, reservationId);
            if (c == null || c == 0) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "关联预约不存在");
        }
        String remark = opt(body, "remark");
        ensureConsumableActive(consumableId);
        String txnNo = nextTxnNo("OUT");
        try {
            jdbc.update("CALL sp_stock_out(?, ?, ?, ?, ?, ?, ?, ?, @after)",
                    txnNo, consumableId, quantity, user.getId(), receiverId, purpose, reservationId, remark);
        } catch (DataAccessException ex) {
            throw mapStockError(ex, consumableId, false);
        }
        Map<String, Object> result = resultOfLatest(txnNo);
        if (Boolean.TRUE.equals(result.get("warning"))) {
            // message handled by controller optionally; keep data
        }
        return result;
    }

    @Transactional
    public Map<String, Object> reverse(LoginUser user, long originalId, String reason) {
        authService.requireAdmin(user);
        if (reason == null || reason.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.REASON_REQUIRED, "冲销必须填写原因");
        }
        Map<String, Object> original = findTxn(originalId);
        if (original == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "原流水不存在");
        String type = String.valueOf(original.get("txn_type"));
        if ("IN_REVERSE".equals(type) || "OUT_REVERSE".equals(type)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.TXN_REVERSE_OF_REVERSE, "冲销流水不能再被冲销");
        }
        Integer already = jdbc.queryForObject("SELECT COUNT(*) FROM stock_transaction WHERE reversed_txn_id = ?", Integer.class, originalId);
        if (already != null && already > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.TXN_ALREADY_REVERSED, "该流水已被冲销，不能重复冲销");
        }
        String txnNo = nextTxnNo("RV");
        try {
            jdbc.update("CALL sp_stock_reverse(?, ?, ?, ?, @after)", txnNo, originalId, user.getId(), reason.trim());
        } catch (DataAccessException ex) {
            throw mapStockError(ex, null, true);
        }
        return resultOfLatest(txnNo);
    }

    public PageResult<Map<String, Object>> pageTxns(LoginUser user, Long consumableId, String txnType, Long receiverId,
                                                    String startDate, String endDate, Integer page, Integer size) {
        authService.requireAdmin(user);
        return pageInternal(null, consumableId, txnType, receiverId, startDate, endDate, page, size, false);
    }

    public PageResult<Map<String, Object>> mineTxns(LoginUser user, Long consumableId, String startDate, String endDate,
                                                   Integer page, Integer size) {
        authService.requireApplicant(user);
        return pageInternal(user.getId(), consumableId, null, null, startDate, endDate, page, size, true);
    }

    public PageResult<Map<String, Object>> warnings(LoginUser user, String keyword, Integer page, Integer size) {
        authService.requireAdmin(user);
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (consumable_code LIKE ? OR consumable_name LIKE ?) ");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM v_stock_warning" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM v_stock_warning" + where + " ORDER BY shortage DESC, consumable_id LIMIT ? OFFSET ?", pageArgs.toArray())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("consumableId", r.get("consumable_id"));
            m.put("consumableCode", r.get("consumable_code"));
            m.put("consumableName", r.get("consumable_name"));
            m.put("unit", r.get("unit"));
            m.put("stockQty", r.get("stock_qty"));
            m.put("warningThreshold", r.get("warning_threshold"));
            m.put("shortage", r.get("shortage"));
            m.put("alertId", r.get("alert_id"));
            m.put("alertSince", ts(r.get("alert_since")));
            list.add(m);
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    public PageResult<Map<String, Object>> alerts(LoginUser user, Long consumableId, String status, Integer page, Integer size) {
        authService.requireAdmin(user);
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (consumableId != null) {
            where.append(" AND a.consumable_id = ? ");
            args.add(consumableId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND a.status = ? ");
            args.add(status);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM stock_alert a" + where, Long.class, args.toArray());
        String sql = """
                SELECT a.*, c.consumable_code, c.consumable_name
                  FROM stock_alert a JOIN consumable c ON c.id = a.consumable_id
                """ + where + " ORDER BY a.created_at DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql, pageArgs.toArray())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("consumableId", r.get("consumable_id"));
            m.put("consumableCode", r.get("consumable_code"));
            m.put("consumableName", r.get("consumable_name"));
            m.put("stockQty", r.get("stock_qty"));
            m.put("thresholdQty", r.get("threshold_qty"));
            m.put("status", r.get("status"));
            m.put("createdAt", ts(r.get("created_at")));
            m.put("resolvedAt", ts(r.get("resolved_at")));
            list.add(m);
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    private PageResult<Map<String, Object>> pageInternal(Long mineReceiverId, Long consumableId, String txnType, Long receiverId,
                                                         String startDate, String endDate, Integer page, Integer size, boolean mine) {
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (mine) {
            where.append(" AND (t.receiver_id = ? OR (t.txn_type = 'OUT_REVERSE' AND EXISTS (SELECT 1 FROM stock_transaction o WHERE o.id = t.reversed_txn_id AND o.receiver_id = ?))) ");
            args.add(mineReceiverId);
            args.add(mineReceiverId);
        }
        if (consumableId != null) {
            where.append(" AND t.consumable_id = ? ");
            args.add(consumableId);
        }
        if (txnType != null && !txnType.isBlank()) {
            where.append(" AND t.txn_type = ? ");
            args.add(txnType);
        }
        if (receiverId != null) {
            where.append(" AND t.receiver_id = ? ");
            args.add(receiverId);
        }
        if (startDate != null && !startDate.isBlank()) {
            where.append(" AND DATE(t.created_at) >= ? ");
            args.add(LocalDate.parse(startDate));
        }
        if (endDate != null && !endDate.isBlank()) {
            where.append(" AND DATE(t.created_at) <= ? ");
            args.add(LocalDate.parse(endDate));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM stock_transaction t" + where, Long.class, args.toArray());
        String sql = """
                SELECT t.*, c.consumable_code, c.consumable_name, c.unit,
                       ru.real_name AS receiver_name, op.real_name AS operator_name,
                       r.reservation_no,
                       ot.txn_no AS reversed_txn_no,
                       (SELECT COUNT(*) FROM stock_transaction x WHERE x.reversed_txn_id = t.id) AS reversed_flag
                  FROM stock_transaction t
                  JOIN consumable c ON c.id = t.consumable_id
                  JOIN sys_user op ON op.id = t.operator_id
                  LEFT JOIN sys_user ru ON ru.id = t.receiver_id
                  LEFT JOIN reservation r ON r.id = t.reservation_id
                  LEFT JOIN stock_transaction ot ON ot.id = t.reversed_txn_id
                """ + where + " ORDER BY t.created_at DESC, t.id DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql, pageArgs.toArray())) {
            list.add(toTxnVo(r));
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    private Map<String, Object> resultOfLatest(String txnNo) {
        Map<String, Object> txn = jdbc.queryForList("""
                SELECT t.*, c.consumable_code, c.consumable_name, c.unit, c.stock_qty AS current_stock, c.warning_threshold, c.status AS c_status,
                       ru.real_name AS receiver_name, op.real_name AS operator_name,
                       r.reservation_no, ot.txn_no AS reversed_txn_no,
                       (SELECT COUNT(*) FROM stock_transaction x WHERE x.reversed_txn_id = t.id) AS reversed_flag
                  FROM stock_transaction t
                  JOIN consumable c ON c.id = t.consumable_id
                  JOIN sys_user op ON op.id = t.operator_id
                  LEFT JOIN sys_user ru ON ru.id = t.receiver_id
                  LEFT JOIN reservation r ON r.id = t.reservation_id
                  LEFT JOIN stock_transaction ot ON ot.id = t.reversed_txn_id
                 WHERE t.txn_no = ?
                """, txnNo).get(0);
        BigDecimal stock = (BigDecimal) txn.get("current_stock");
        BigDecimal threshold = (BigDecimal) txn.get("warning_threshold");
        boolean warning = "ACTIVE".equals(String.valueOf(txn.get("c_status"))) && stock.compareTo(threshold) <= 0;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("transaction", toTxnVo(txn));
        data.put("stockQty", stock);
        data.put("warning", warning);
        return data;
    }

    private Map<String, Object> toTxnVo(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("txnNo", r.get("txn_no"));
        m.put("consumableId", r.get("consumable_id"));
        m.put("consumableCode", r.get("consumable_code"));
        m.put("consumableName", r.get("consumable_name"));
        m.put("unit", r.get("unit"));
        m.put("txnType", r.get("txn_type"));
        m.put("quantity", r.get("quantity"));
        m.put("beforeQty", r.get("before_qty"));
        m.put("afterQty", r.get("after_qty"));
        m.put("receiverId", r.get("receiver_id"));
        m.put("receiverName", r.get("receiver_name"));
        m.put("purpose", r.get("purpose"));
        m.put("source", r.get("source"));
        m.put("reservationId", r.get("reservation_id"));
        m.put("reservationNo", r.get("reservation_no"));
        m.put("reversedTxnId", r.get("reversed_txn_id"));
        m.put("reversedTxnNo", r.get("reversed_txn_no"));
        m.put("reverseReason", r.get("reverse_reason"));
        Object flag = r.get("reversed_flag");
        m.put("reversed", flag != null && ((Number) flag).intValue() > 0);
        m.put("operatorId", r.get("operator_id"));
        m.put("operatorName", r.get("operator_name"));
        m.put("remark", r.get("remark"));
        m.put("createdAt", ts(r.get("created_at")));
        return m;
    }

    private void ensureConsumableActive(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, status FROM consumable WHERE id = ?", id);
        if (list.isEmpty()) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "耗材不存在");
        if (!"ACTIVE".equals(String.valueOf(list.get(0).get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.CONSUMABLE_DISABLED, "耗材已停用，不能入库或出库");
        }
    }

    private Map<String, Object> findTxn(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM stock_transaction WHERE id = ?", id);
        return list.isEmpty() ? null : list.get(0);
    }

    private Map<String, Object> findUser(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT u.id, r.role_code FROM sys_user u JOIN sys_role r ON r.id = u.role_id WHERE u.id = ?
                """, id);
        return list.isEmpty() ? null : list.get(0);
    }

    private String nextTxnNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
    }

    private BizException mapStockError(DataAccessException ex, Long consumableId, boolean reverse) {
        String msg = ex.getMostSpecificCause().getMessage();
        if (msg == null) msg = ex.getMessage();
        if (msg != null) {
            if (msg.contains("库存不足") || msg.contains("不能为负")) {
                if (reverse) {
                    return new BizException(HttpStatus.CONFLICT, ErrorCodes.REVERSE_NEGATIVE, "冲销后库存将为负，不能冲销");
                }
                String current = "";
                if (consumableId != null) {
                    List<BigDecimal> stocks = jdbc.queryForList("SELECT stock_qty FROM consumable WHERE id = ?", BigDecimal.class, consumableId);
                    if (!stocks.isEmpty() && stocks.get(0) != null) {
                        current = stocks.get(0).stripTrailingZeros().toPlainString();
                    }
                }
                return new BizException(HttpStatus.CONFLICT, ErrorCodes.STOCK_INSUFFICIENT, "库存不足，当前库存为 " + current);
            }
            if (msg.contains("已停用")) {
                return new BizException(HttpStatus.CONFLICT, ErrorCodes.CONSUMABLE_DISABLED, "耗材已停用，不能入库或出库");
            }
            if (msg.contains("已被冲销")) {
                return new BizException(HttpStatus.CONFLICT, ErrorCodes.TXN_ALREADY_REVERSED, "该流水已被冲销，不能重复冲销");
            }
            if (msg.contains("不能再被冲销")) {
                return new BizException(HttpStatus.CONFLICT, ErrorCodes.TXN_REVERSE_OF_REVERSE, "冲销流水不能再被冲销");
            }
            if (msg.contains("领用人")) {
                return new BizException(HttpStatus.CONFLICT, ErrorCodes.RECEIVER_ROLE, "领用人须为学生或教师");
            }
            if (msg.contains("冲销必须填写原因")) {
                return new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.REASON_REQUIRED, "冲销必须填写原因");
            }
            if (msg.contains("数量必须大于")) {
                return new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "数量必须为大于 0 且最多两位小数的数");
            }
        }
        return new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, msg == null ? "库存操作失败" : msg);
    }

    private static BigDecimal parseQty(Object o) {
        if (o == null || String.valueOf(o).isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "数量必须为大于 0 且最多两位小数的数");
        }
        try {
            BigDecimal q = new BigDecimal(String.valueOf(o));
            if (q.compareTo(BigDecimal.ZERO) <= 0 || q.scale() > 2) {
                throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "数量必须为大于 0 且最多两位小数的数");
            }
            return q;
        } catch (NumberFormatException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "数量必须为大于 0 且最多两位小数的数");
        }
    }

    private static String ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(DTF);
        return String.valueOf(o);
    }

    private static String opt(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) return null;
        return String.valueOf(v).trim();
    }

    private static Long reqLong(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, key + " 不能为空");
        return Long.valueOf(String.valueOf(v));
    }

    private static Long longOrNull(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Long.valueOf(String.valueOf(o));
    }
}
