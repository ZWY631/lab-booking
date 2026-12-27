package com.labbooking.statistics;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.BizException;
import com.labbooking.common.ErrorCodes;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class StatisticsService {
    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public StatisticsService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    public Map<String, Object> equipmentUtilization(LoginUser user, String startDate, String endDate,
                                                    Long equipmentId, Long labId, String sortBy, String order) {
        authService.requireStats(user);
        LocalDate d1 = parseDate(startDate, "startDate");
        LocalDate d2 = parseDate(endDate, "endDate");
        if (d1.isAfter(d2)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.STAT_DATE_RANGE, "统计开始日期不能晚于结束日期");
        }
        long days = ChronoUnit.DAYS.between(d1, d2) + 1;
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (equipmentId != null) {
            where.append(" AND e.id = ? ");
            args.add(equipmentId);
        }
        if (labId != null) {
            where.append(" AND e.lab_id = ? ");
            args.add(labId);
        }
        List<Map<String, Object>> equipment = jdbc.queryForList("""
                SELECT e.id, e.equipment_code, e.equipment_name, e.daily_open_hours, l.lab_name
                  FROM equipment e JOIN laboratory l ON l.id = e.lab_id
                """ + where + " ORDER BY e.id", args.toArray());

        List<Map<String, Object>> items = new ArrayList<>();
        BigDecimal sumUsed = BigDecimal.ZERO;
        BigDecimal sumAvailable = BigDecimal.ZERO;
        int sumNoShow = 0;
        for (Map<String, Object> e : equipment) {
            long eid = ((Number) e.get("id")).longValue();
            BigDecimal daily = (BigDecimal) e.get("daily_open_hours");
            BigDecimal availableHours = daily.multiply(BigDecimal.valueOf(days));
            BigDecimal usedMinutes = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(
                      TIMESTAMPDIFF(MINUTE,
                        GREATEST(ur.actual_start_time, ?),
                        LEAST(ur.actual_end_time, ?)
                      )
                    ), 0)
                      FROM usage_record ur
                      JOIN reservation r ON r.id = ur.reservation_id
                     WHERE ur.equipment_id = ?
                       AND r.status = 'COMPLETED'
                       AND ur.actual_end_time IS NOT NULL
                       AND ur.actual_start_time < ?
                       AND ur.actual_end_time > ?
                    """, BigDecimal.class,
                    d1.atStartOfDay(), d2.plusDays(1).atStartOfDay(),
                    eid,
                    d2.plusDays(1).atStartOfDay(), d1.atStartOfDay());
            if (usedMinutes == null) usedMinutes = BigDecimal.ZERO;
            if (usedMinutes.compareTo(BigDecimal.ZERO) < 0) usedMinutes = BigDecimal.ZERO;
            BigDecimal usedHours = usedMinutes.divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
            BigDecimal reservedMinutes = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(
                      TIMESTAMPDIFF(MINUTE,
                        GREATEST(r.start_time, ?),
                        LEAST(r.end_time, ?)
                      )
                    ), 0)
                      FROM reservation r
                     WHERE r.equipment_id = ?
                       AND r.status IN ('APPROVED','IN_USE','COMPLETED','NO_SHOW')
                       AND r.start_time < ?
                       AND r.end_time > ?
                    """, BigDecimal.class,
                    d1.atStartOfDay(), d2.plusDays(1).atStartOfDay(),
                    eid,
                    d2.plusDays(1).atStartOfDay(), d1.atStartOfDay());
            if (reservedMinutes == null || reservedMinutes.compareTo(BigDecimal.ZERO) < 0) reservedMinutes = BigDecimal.ZERO;
            BigDecimal reservedHours = reservedMinutes.divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
            Integer noShow = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM reservation
                     WHERE equipment_id = ? AND status = 'NO_SHOW'
                       AND DATE(start_time) BETWEEN ? AND ?
                    """, Integer.class, eid, d1, d2);
            int noShowCount = noShow == null ? 0 : noShow;
            BigDecimal utilization = availableHours.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : usedHours.multiply(BigDecimal.valueOf(100)).divide(availableHours, 2, RoundingMode.HALF_UP);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("equipmentId", eid);
            item.put("equipmentCode", e.get("equipment_code"));
            item.put("equipmentName", e.get("equipment_name"));
            item.put("labName", e.get("lab_name"));
            item.put("dailyOpenHours", daily);
            item.put("usedHours", usedHours.setScale(2, RoundingMode.HALF_UP));
            item.put("availableHours", availableHours.setScale(2, RoundingMode.HALF_UP));
            item.put("utilization", utilization);
            item.put("reservedHours", reservedHours.setScale(2, RoundingMode.HALF_UP));
            item.put("noShowCount", noShowCount);
            items.add(item);
            sumUsed = sumUsed.add(usedHours);
            sumAvailable = sumAvailable.add(availableHours);
            sumNoShow += noShowCount;
        }
        Comparator<Map<String, Object>> cmp;
        if ("utilization".equalsIgnoreCase(sortBy)) {
            cmp = Comparator.comparing(m -> (BigDecimal) m.get("utilization"));
        } else {
            cmp = Comparator.comparing(m -> String.valueOf(m.get("equipmentCode")));
        }
        if ("desc".equalsIgnoreCase(order)) cmp = cmp.reversed();
        items.sort(cmp);
        BigDecimal summaryUtil = sumAvailable.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : sumUsed.multiply(BigDecimal.valueOf(100)).divide(sumAvailable, 2, RoundingMode.HALF_UP);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("usedHours", sumUsed.setScale(2, RoundingMode.HALF_UP));
        summary.put("availableHours", sumAvailable.setScale(2, RoundingMode.HALF_UP));
        summary.put("utilization", summaryUtil);
        summary.put("noShowCount", sumNoShow);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("startDate", d1.toString());
        data.put("endDate", d2.toString());
        data.put("days", days);
        data.put("items", items);
        data.put("summary", summary);
        return data;
    }

    public Map<String, Object> consumableConsumption(LoginUser user, String startDate, String endDate,
                                                     Long consumableId, Long categoryId, String groupBy,
                                                     String sortBy, String order) {
        authService.requireStats(user);
        LocalDate d1 = parseDate(startDate, "startDate");
        LocalDate d2 = parseDate(endDate, "endDate");
        if (d1.isAfter(d2)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.STAT_DATE_RANGE, "统计开始日期不能晚于结束日期");
        }
        String gb = groupBy == null || groupBy.isBlank() ? "CONSUMABLE" : groupBy;
        if (!Set.of("CONSUMABLE", "RECEIVER", "RECEIVER_ROLE").contains(gb)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "groupBy 取值不合法");
        }
        StringBuilder where = new StringBuilder(" WHERE DATE(t.created_at) BETWEEN ? AND ? ");
        List<Object> args = new ArrayList<>();
        args.add(d1); args.add(d2);
        if (consumableId != null) {
            where.append(" AND t.consumable_id = ? ");
            args.add(consumableId);
        }
        if (categoryId != null) {
            where.append(" AND c.category_id = ? ");
            args.add(categoryId);
        }
        String select;
        String group;
        if ("RECEIVER".equals(gb)) {
            select = """
                    SELECT t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty,
                           t.receiver_id, u.real_name AS receiver_name, r.role_code AS receiver_role_code,
                           SUM(CASE WHEN t.txn_type='OUT' THEN t.quantity ELSE 0 END) AS out_qty,
                           SUM(CASE WHEN t.txn_type='OUT_REVERSE' THEN t.quantity ELSE 0 END) AS out_reverse_qty,
                           SUM(CASE WHEN t.txn_type='IN' THEN t.quantity ELSE 0 END) AS in_qty
                      FROM stock_transaction t
                      JOIN consumable c ON c.id = t.consumable_id
                      LEFT JOIN stock_transaction o ON o.id = t.reversed_txn_id
                      LEFT JOIN sys_user u ON u.id = COALESCE(t.receiver_id, o.receiver_id)
                      LEFT JOIN sys_role r ON r.id = u.role_id
                    """;
            group = " GROUP BY t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty, t.receiver_id, u.real_name, r.role_code ";
            where.append(" AND t.txn_type IN ('OUT','OUT_REVERSE','IN') ");
        } else if ("RECEIVER_ROLE".equals(gb)) {
            select = """
                    SELECT t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty,
                           r.role_code AS receiver_role_code,
                           SUM(CASE WHEN t.txn_type='OUT' THEN t.quantity ELSE 0 END) AS out_qty,
                           SUM(CASE WHEN t.txn_type='OUT_REVERSE' THEN t.quantity ELSE 0 END) AS out_reverse_qty,
                           SUM(CASE WHEN t.txn_type='IN' THEN t.quantity ELSE 0 END) AS in_qty
                      FROM stock_transaction t
                      JOIN consumable c ON c.id = t.consumable_id
                      LEFT JOIN stock_transaction o ON o.id = t.reversed_txn_id
                      LEFT JOIN sys_user u ON u.id = COALESCE(t.receiver_id, o.receiver_id)
                      LEFT JOIN sys_role r ON r.id = u.role_id
                    """;
            group = " GROUP BY t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty, r.role_code ";
            where.append(" AND t.txn_type IN ('OUT','OUT_REVERSE','IN') ");
        } else {
            select = """
                    SELECT t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty,
                           SUM(CASE WHEN t.txn_type='OUT' THEN t.quantity ELSE 0 END) AS out_qty,
                           SUM(CASE WHEN t.txn_type='OUT_REVERSE' THEN t.quantity ELSE 0 END) AS out_reverse_qty,
                           SUM(CASE WHEN t.txn_type='IN' THEN t.quantity ELSE 0 END) AS in_qty
                      FROM stock_transaction t
                      JOIN consumable c ON c.id = t.consumable_id
                    """;
            group = " GROUP BY t.consumable_id, c.consumable_code, c.consumable_name, c.unit, c.stock_qty ";
            where.append(" AND t.txn_type IN ('OUT','OUT_REVERSE','IN') ");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(select + where + group, args.toArray());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            BigDecimal outQty = (BigDecimal) r.get("out_qty");
            BigDecimal outReverse = (BigDecimal) r.get("out_reverse_qty");
            BigDecimal inQty = (BigDecimal) r.get("in_qty");
            if (outQty == null) outQty = BigDecimal.ZERO;
            if (outReverse == null) outReverse = BigDecimal.ZERO;
            if (inQty == null) inQty = BigDecimal.ZERO;
            BigDecimal consumption = outQty.subtract(outReverse);
            if (consumption.compareTo(BigDecimal.ZERO) == 0 && inQty.compareTo(BigDecimal.ZERO) == 0) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("consumableId", r.get("consumable_id"));
            item.put("consumableCode", r.get("consumable_code"));
            item.put("consumableName", r.get("consumable_name"));
            item.put("unit", r.get("unit"));
            item.put("outQty", outQty);
            item.put("outReverseQty", outReverse);
            item.put("consumption", consumption);
            item.put("inQty", inQty);
            item.put("stockQty", r.get("stock_qty"));
            if ("RECEIVER".equals(gb)) {
                item.put("receiverId", r.get("receiver_id"));
                item.put("receiverName", r.get("receiver_name"));
                item.put("receiverRoleCode", r.get("receiver_role_code"));
            } else if ("RECEIVER_ROLE".equals(gb)) {
                item.put("receiverRoleCode", r.get("receiver_role_code"));
            }
            items.add(item);
        }
        Comparator<Map<String, Object>> cmp;
        if ("consumption".equalsIgnoreCase(sortBy)) {
            cmp = Comparator.comparing(m -> (BigDecimal) m.get("consumption"));
        } else {
            cmp = Comparator.comparing(m -> String.valueOf(m.get("consumableCode")));
        }
        if ("desc".equalsIgnoreCase(order)) cmp = cmp.reversed();
        items.sort(cmp);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("startDate", d1.toString());
        data.put("endDate", d2.toString());
        data.put("groupBy", gb);
        data.put("items", items);
        return data;
    }

    private LocalDate parseDate(String s, String field) {
        if (s == null || s.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, field + " 不能为空");
        }
        try {
            return LocalDate.parse(s);
        } catch (Exception e) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, field + " 格式错误");
        }
    }
}
