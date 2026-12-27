package com.labbooking.equipment;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class EquipmentService {
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public EquipmentService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    public PageResult<Map<String, Object>> page(LoginUser user, String keyword, Long labId, String status,
                                                Integer page, Integer size) {
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (e.equipment_code LIKE ? OR e.equipment_name LIKE ? OR IFNULL(e.model,'') LIKE ?) ");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (labId != null) {
            where.append(" AND e.lab_id = ? ");
            args.add(labId);
        }
        if (user.isApplicant()) {
            if (status == null || status.isBlank()) {
                where.append(" AND e.status = 'AVAILABLE' ");
            } else if (!"ALL".equalsIgnoreCase(status)) {
                where.append(" AND e.status = ? ");
                args.add(status);
            }
        } else if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND e.status = ? ");
            args.add(status);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM equipment e" + where, Long.class, args.toArray());
        String sql = """
                SELECT e.*, l.lab_name FROM equipment e
                  JOIN laboratory l ON l.id = e.lab_id
                """ + where + " ORDER BY e.id LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql, pageArgs.toArray())) {
            list.add(toVo(r));
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    public Map<String, Object> detail(long id) {
        Map<String, Object> r = find(id);
        if (r == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        return toVo(r);
    }

    public Map<String, Object> occupancy(LoginUser user, long id, String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "date 不能为空");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(dateStr);
        } catch (Exception e) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "date 格式错误");
        }
        Map<String, Object> eq = find(id);
        if (eq == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.id, r.start_time, r.end_time, r.status, r.purpose, r.applicant_id, u.real_name
                  FROM reservation r
                  JOIN sys_user u ON u.id = r.applicant_id
                 WHERE r.equipment_id = ? AND r.occupies = 1
                   AND DATE(r.start_time) = ?
                 ORDER BY r.start_time
                """, id, date);
        List<Map<String, Object>> occupied = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("reservationId", r.get("id"));
            item.put("startTime", ts(r.get("start_time")));
            item.put("endTime", ts(r.get("end_time")));
            item.put("status", r.get("status"));
            if (user.isAdmin()) {
                item.put("applicantId", r.get("applicant_id"));
                item.put("applicantName", r.get("real_name"));
                item.put("purpose", r.get("purpose"));
            }
            occupied.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("equipmentId", id);
        data.put("equipmentName", eq.get("equipment_name"));
        data.put("equipmentStatus", eq.get("status"));
        data.put("date", date.toString());
        data.put("openStart", "08:00");
        data.put("openEnd", "22:00");
        data.put("occupied", occupied);
        return data;
    }

    @Transactional
    public Map<String, Object> create(LoginUser user, Map<String, Object> body) {
        authService.requireAdmin(user);
        String code = req(body, "equipmentCode");
        String name = req(body, "equipmentName");
        String model = opt(body, "model");
        Long labId = reqLong(body, "labId");
        String location = opt(body, "location");
        String status = opt(body, "status");
        if (status == null) status = "AVAILABLE";
        validateStatus(status);
        BigDecimal hours = body.get("dailyOpenHours") == null ? new BigDecimal("14.00") : new BigDecimal(String.valueOf(body.get("dailyOpenHours")));
        if (hours.compareTo(BigDecimal.ZERO) <= 0 || hours.compareTo(new BigDecimal("24")) > 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "dailyOpenHours 须大于 0 且不超过 24");
        }
        String description = opt(body, "description");
        if (!labExists(labId)) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "实验室不存在");
        if (codeExists(code, null)) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.EQUIPMENT_CODE_EXISTS, "设备编号已存在");
        jdbc.update("""
                INSERT INTO equipment (equipment_code, equipment_name, model, lab_id, location, status, daily_open_hours, description)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, code, name, model, labId, location, status, hours, description);
        long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> update(LoginUser user, long id, Map<String, Object> body) {
        authService.requireAdmin(user);
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        String code = req(body, "equipmentCode");
        String name = req(body, "equipmentName");
        String model = opt(body, "model");
        Long labId = reqLong(body, "labId");
        String location = opt(body, "location");
        BigDecimal hours = body.get("dailyOpenHours") == null ? new BigDecimal("14.00") : new BigDecimal(String.valueOf(body.get("dailyOpenHours")));
        if (hours.compareTo(BigDecimal.ZERO) <= 0 || hours.compareTo(new BigDecimal("24")) > 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "dailyOpenHours 须大于 0 且不超过 24");
        }
        String description = opt(body, "description");
        if (!labExists(labId)) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "实验室不存在");
        if (codeExists(code, id)) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.EQUIPMENT_CODE_EXISTS, "设备编号已存在");
        jdbc.update("""
                UPDATE equipment SET equipment_code=?, equipment_name=?, model=?, lab_id=?, location=?, daily_open_hours=?, description=?
                 WHERE id=?
                """, code, name, model, labId, location, hours, description, id);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> updateStatus(LoginUser user, long id, String status) {
        authService.requireAdmin(user);
        validateStatus(status);
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        jdbc.update("UPDATE equipment SET status = ? WHERE id = ?", status, id);
        List<Map<String, Object>> affected = new ArrayList<>();
        if (!"AVAILABLE".equals(status)) {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT r.id, r.reservation_no, r.start_time, r.end_time, r.status, u.real_name
                      FROM reservation r JOIN sys_user u ON u.id = r.applicant_id
                     WHERE r.equipment_id = ? AND r.status IN ('PENDING','APPROVED') AND r.start_time > NOW()
                     ORDER BY r.start_time
                    """, id);
            for (Map<String, Object> r : rows) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", r.get("id"));
                m.put("reservationNo", r.get("reservation_no"));
                m.put("applicantName", r.get("real_name"));
                m.put("startTime", ts(r.get("start_time")));
                m.put("endTime", ts(r.get("end_time")));
                m.put("status", r.get("status"));
                affected.add(m);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> eq = new LinkedHashMap<>();
        eq.put("id", id);
        eq.put("status", status);
        data.put("equipment", eq);
        data.put("affectedReservations", affected);
        return data;
    }

    @Transactional
    public void delete(LoginUser user, long id) {
        authService.requireAdmin(user);
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        Integer resv = jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE equipment_id = ?", Integer.class, id);
        Integer usage = jdbc.queryForObject("SELECT COUNT(*) FROM usage_record WHERE equipment_id = ?", Integer.class, id);
        if ((resv != null && resv > 0) || (usage != null && usage > 0)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.EQUIPMENT_HAS_HISTORY, "设备有预约或使用记录，不能删除，请改为停用");
        }
        jdbc.update("DELETE FROM equipment WHERE id = ?", id);
    }

    public Map<String, Object> find(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT e.*, l.lab_name FROM equipment e JOIN laboratory l ON l.id = e.lab_id WHERE e.id = ?
                """, id);
        return list.isEmpty() ? null : list.get(0);
    }

    private boolean labExists(long id) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM laboratory WHERE id = ?", Integer.class, id);
        return c != null && c > 0;
    }

    private boolean codeExists(String code, Long exclude) {
        Integer c = exclude == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM equipment WHERE equipment_code = ?", Integer.class, code)
                : jdbc.queryForObject("SELECT COUNT(*) FROM equipment WHERE equipment_code = ? AND id <> ?", Integer.class, code, exclude);
        return c != null && c > 0;
    }

    private void validateStatus(String status) {
        if (!Set.of("AVAILABLE", "MAINTENANCE", "DISABLED", "SCRAPPED").contains(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "状态取值不合法");
        }
    }

    private Map<String, Object> toVo(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("equipmentCode", r.get("equipment_code"));
        m.put("equipmentName", r.get("equipment_name"));
        m.put("model", r.get("model"));
        m.put("labId", r.get("lab_id"));
        m.put("labName", r.get("lab_name"));
        m.put("location", r.get("location"));
        m.put("status", r.get("status"));
        m.put("dailyOpenHours", r.get("daily_open_hours"));
        m.put("description", r.get("description"));
        m.put("createdAt", ts(r.get("created_at")));
        m.put("updatedAt", ts(r.get("updated_at")));
        return m;
    }

    private static String ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(DTF);
        return String.valueOf(o);
    }

    private static String req(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, key + " 不能为空");
        }
        return String.valueOf(v).trim();
    }

    private static String opt(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) return null;
        return String.valueOf(v).trim();
    }

    private static Long reqLong(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, key + " 不能为空");
        }
        return Long.valueOf(String.valueOf(v));
    }
}
