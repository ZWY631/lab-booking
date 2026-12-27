package com.labbooking.reservation;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ReservationService {
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public ReservationService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    public Map<String, Object> conflictCheck(LoginUser user, Map<String, Object> body) {
        authService.requireApplicant(user);
        long equipmentId = reqLong(body, "equipmentId");
        LocalDateTime start = parseDt(req(body, "startTime"), "startTime");
        LocalDateTime end = parseDt(req(body, "endTime"), "endTime");
        List<String> reasons = new ArrayList<>();
        try {
            validateTimeRules(start, end, LocalDateTime.now());
        } catch (BizException ex) {
            reasons.add(ex.getMessage());
        }
        Map<String, Object> eq = findEquipment(equipmentId);
        if (eq == null) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        }
        if (!"AVAILABLE".equals(String.valueOf(eq.get("status")))) {
            reasons.add("设备当前不可预约（维修中、停用或报废）");
        }
        Integer conflict = jdbc.queryForObject("""
                SELECT COUNT(*) FROM reservation
                 WHERE equipment_id = ? AND occupies = 1
                   AND start_time < ? AND end_time > ?
                """, Integer.class, equipmentId, Timestamp.valueOf(end), Timestamp.valueOf(start));
        if (conflict != null && conflict > 0) {
            reasons.add("该时段已被占用");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("available", reasons.isEmpty());
        data.put("conflict", conflict != null && conflict > 0);
        data.put("reasons", reasons);
        return data;
    }

    @Transactional
    public Map<String, Object> submit(LoginUser user, Map<String, Object> body) {
        if (user.isAdmin()) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "管理员不能提交预约");
        }
        authService.requireApplicant(user);
        long equipmentId = reqLong(body, "equipmentId");
        LocalDateTime start = parseDt(req(body, "startTime"), "startTime");
        LocalDateTime end = parseDt(req(body, "endTime"), "endTime");
        String purpose = opt(body, "purpose");
        LocalDateTime now = LocalDateTime.now();
        validateTimeRules(start, end, now);

        // 1. lock equipment row
        List<Map<String, Object>> eqRows = jdbc.queryForList(
                "SELECT id, status FROM equipment WHERE id = ? FOR UPDATE", equipmentId);
        if (eqRows.isEmpty()) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "设备不存在");
        }
        if (!"AVAILABLE".equals(String.valueOf(eqRows.get(0).get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.EQUIPMENT_UNAVAILABLE, "设备当前不可预约（维修中、停用或报废）");
        }

        // 2. locking read for conflict
        Integer conflict = jdbc.queryForObject("""
                SELECT COUNT(*) FROM reservation
                 WHERE equipment_id = ? AND occupies = 1
                   AND start_time < ? AND end_time > ?
                 FOR UPDATE
                """, Integer.class, equipmentId, Timestamp.valueOf(end), Timestamp.valueOf(start));
        if (conflict != null && conflict > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_CONFLICT, "该时段已被占用");
        }

        // 3. insert PENDING
        String no = "R" + start.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
        try {
            jdbc.update("""
                    INSERT INTO reservation (reservation_no, equipment_id, applicant_id, start_time, end_time, purpose, status)
                    VALUES (?, ?, ?, ?, ?, ?, 'PENDING')
                    """, no, equipmentId, user.getId(), Timestamp.valueOf(start), Timestamp.valueOf(end), purpose);
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            if (msg.contains("预约冲突") || msg.contains("已被预约")) {
                throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_CONFLICT, "该时段已被占用");
            }
            throw ex;
        }
        long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return detail(user, id);
    }

    public PageResult<Map<String, Object>> mine(LoginUser user, String status, Long equipmentId,
                                               String startDate, String endDate, Integer page, Integer size) {
        authService.requireApplicant(user);
        autoRejectOverdue();
        return pageInternal(user.getId(), null, status, equipmentId, null, null, startDate, endDate, page, size);
    }

    public PageResult<Map<String, Object>> all(LoginUser user, String status, Long equipmentId, Long applicantId,
                                              String applicantKeyword, String startDate, String endDate,
                                              Integer page, Integer size) {
        authService.requireAdmin(user);
        autoRejectOverdue();
        return pageInternal(null, null, status, equipmentId, applicantId, applicantKeyword, startDate, endDate, page, size);
    }

    public Map<String, Object> detail(LoginUser user, long id) {
        autoRejectOverdueFor(id);
        Map<String, Object> vo = loadVo(id);
        if (vo == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "预约不存在");
        if (!user.isAdmin() && !Objects.equals(((Number) vo.get("applicantId")).longValue(), user.getId())) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN_OTHER, "无权访问他人数据");
        }
        return vo;
    }

    public List<Map<String, Object>> statusLogs(LoginUser user, long id) {
        detail(user, id);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT l.id, l.from_status, l.to_status, l.operator_id, u.real_name, l.reason, l.changed_at
                  FROM reservation_status_log l
                  LEFT JOIN sys_user u ON u.id = l.operator_id
                 WHERE l.reservation_id = ?
                 ORDER BY l.changed_at, l.id
                """, id);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("fromStatus", r.get("from_status"));
            m.put("toStatus", r.get("to_status"));
            m.put("operatorId", r.get("operator_id"));
            m.put("operatorName", r.get("real_name"));
            m.put("reason", r.get("reason"));
            m.put("changedAt", ts(r.get("changed_at")));
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> cancel(LoginUser user, long id, String reason) {
        Map<String, Object> row = lockReservation(id);
        String status = String.valueOf(row.get("status"));
        long applicantId = ((Number) row.get("applicant_id")).longValue();
        LocalDateTime start = ((Timestamp) row.get("start_time")).toLocalDateTime();
        boolean admin = user.isAdmin();
        if (!admin && user.getId() != applicantId) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN_OTHER, "只能取消本人的预约");
        }
        if (!"PENDING".equals(status) && !"APPROVED".equals(status)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_STATUS, "只有待审核或已通过的预约可以取消");
        }
        if (admin) {
            if (reason == null || reason.isBlank()) {
                throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.REASON_REQUIRED, "管理员取消预约必须填写取消原因");
            }
        } else if ("APPROVED".equals(status) && !LocalDateTime.now().isBefore(start)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_CANCEL_LATE, "已通过的预约在开始时刻之后不能自行取消，请联系管理员");
        }
        int n = jdbc.update("""
                UPDATE reservation SET status='CANCELLED', cancelled_by=?, cancelled_at=NOW(), cancel_reason=?
                 WHERE id=? AND status=?
                """, user.getId(), blank(reason), id, status);
        if (n == 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约状态已变化，请刷新");
        }
        return detail(user, id);
    }

    @Transactional
    public Map<String, Object> audit(LoginUser user, long id, String action, String comment) {
        authService.requireAdmin(user);
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "审核动作只能是 APPROVE 或 REJECT");
        }
        if ("REJECT".equals(action) && (comment == null || comment.isBlank())) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.REASON_REQUIRED, "驳回必须填写驳回原因");
        }
        Map<String, Object> row = lockReservation(id);
        if (!"PENDING".equals(String.valueOf(row.get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约不存在或已不是待审核状态，请刷新");
        }
        LocalDateTime start = ((Timestamp) row.get("start_time")).toLocalDateTime();
        if ("APPROVE".equals(action)) {
            if (!LocalDateTime.now().isBefore(start)) {
                throw new BizException(HttpStatus.CONFLICT, ErrorCodes.AUDIT_OVERDUE, "预约已到开始时刻仍未审核，不能通过，只能驳回");
            }
            long equipmentId = ((Number) row.get("equipment_id")).longValue();
            jdbc.queryForList("SELECT id FROM equipment WHERE id = ? FOR UPDATE", equipmentId);
            Integer conflict = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM reservation
                     WHERE equipment_id = ? AND id <> ? AND occupies = 1
                       AND start_time < ? AND end_time > ?
                     FOR UPDATE
                    """, Integer.class, equipmentId, id, row.get("end_time"), row.get("start_time"));
            if (conflict != null && conflict > 0) {
                throw new BizException(HttpStatus.CONFLICT, ErrorCodes.AUDIT_CONFLICT, "该时段已被其他预约占用，不能通过");
            }
        }
        String newStatus = "APPROVE".equals(action) ? "APPROVED" : "REJECTED";
        int n = jdbc.update("""
                UPDATE reservation SET status=?, reviewer_id=?, reviewed_at=NOW(), review_comment=?
                 WHERE id=? AND status='PENDING'
                """, newStatus, user.getId(), blank(comment), id);
        if (n == 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约不存在或已不是待审核状态，请刷新");
        }
        return detail(user, id);
    }

    public void validateTimeRules(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (!end.isAfter(start)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TIME_RULE, "结束时刻必须晚于开始时刻");
        }
        if (!start.isAfter(now)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_START_PAST, "预约开始时刻必须晚于当前时刻");
        }
        LocalDate maxDate = now.toLocalDate().plusDays(14);
        if (start.toLocalDate().isAfter(maxDate)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TOO_FAR, "最多只能提前 14 天预约");
        }
        if (start.getMinute() % 30 != 0 || start.getSecond() != 0 || start.getNano() != 0
                || end.getMinute() % 30 != 0 || end.getSecond() != 0 || end.getNano() != 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TIME_RULE, "预约时间必须为整点或半点");
        }
        long minutes = ChronoUnit.MINUTES.between(start, end);
        if (minutes < 30 || minutes > 240) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TIME_RULE, "单次预约时长须为 30 分钟至 4 小时");
        }
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TIME_RULE, "预约不能跨天");
        }
        LocalTime open = LocalTime.of(8, 0);
        LocalTime close = LocalTime.of(22, 0);
        if (start.toLocalTime().isBefore(open) || end.toLocalTime().isAfter(close)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_TIME_RULE, "预约时间须在每天 08:00–22:00 之间");
        }
    }

    public void autoRejectOverdue() {
        jdbc.update("""
                UPDATE reservation
                   SET status='REJECTED', review_comment='逾期未审核', reviewed_at=NOW()
                 WHERE status='PENDING' AND start_time <= NOW()
                """);
    }

    private void autoRejectOverdueFor(long id) {
        jdbc.update("""
                UPDATE reservation
                   SET status='REJECTED', review_comment='逾期未审核', reviewed_at=NOW()
                 WHERE id=? AND status='PENDING' AND start_time <= NOW()
                """, id);
    }

    private PageResult<Map<String, Object>> pageInternal(Long applicantId, Long ignore, String status, Long equipmentId,
                                                         Long filterApplicantId, String applicantKeyword,
                                                         String startDate, String endDate, Integer page, Integer size) {
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (applicantId != null) {
            where.append(" AND r.applicant_id = ? ");
            args.add(applicantId);
        }
        if (filterApplicantId != null) {
            where.append(" AND r.applicant_id = ? ");
            args.add(filterApplicantId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status = ? ");
            args.add(status);
        }
        if (equipmentId != null) {
            where.append(" AND r.equipment_id = ? ");
            args.add(equipmentId);
        }
        if (applicantKeyword != null && !applicantKeyword.isBlank()) {
            where.append(" AND (u.username LIKE ? OR u.real_name LIKE ?) ");
            String k = "%" + applicantKeyword.trim() + "%";
            args.add(k); args.add(k);
        }
        if (startDate != null && !startDate.isBlank()) {
            where.append(" AND DATE(r.start_time) >= ? ");
            args.add(LocalDate.parse(startDate));
        }
        if (endDate != null && !endDate.isBlank()) {
            where.append(" AND DATE(r.start_time) <= ? ");
            args.add(LocalDate.parse(endDate));
        }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM reservation r
                  JOIN sys_user u ON u.id = r.applicant_id
                """ + where, Long.class, args.toArray());
        String sql = """
                SELECT r.*, e.equipment_code, e.equipment_name, l.lab_name,
                       u.real_name AS applicant_name, ur.role_code AS applicant_role_code,
                       rv.real_name AS reviewer_name, cb.real_name AS cancelled_by_name,
                       ns.real_name AS no_show_by_name, urc.id AS usage_record_id
                  FROM reservation r
                  JOIN equipment e ON e.id = r.equipment_id
                  JOIN laboratory l ON l.id = e.lab_id
                  JOIN sys_user u ON u.id = r.applicant_id
                  JOIN sys_role ur ON ur.id = u.role_id
                  LEFT JOIN sys_user rv ON rv.id = r.reviewer_id
                  LEFT JOIN sys_user cb ON cb.id = r.cancelled_by
                  LEFT JOIN sys_user ns ON ns.id = r.no_show_by
                  LEFT JOIN usage_record urc ON urc.reservation_id = r.id
                """ + where + " ORDER BY r.start_time DESC, r.id DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql, pageArgs.toArray())) {
            list.add(toVo(r));
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    private Map<String, Object> loadVo(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT r.*, e.equipment_code, e.equipment_name, l.lab_name,
                       u.real_name AS applicant_name, ur.role_code AS applicant_role_code,
                       rv.real_name AS reviewer_name, cb.real_name AS cancelled_by_name,
                       ns.real_name AS no_show_by_name, urc.id AS usage_record_id
                  FROM reservation r
                  JOIN equipment e ON e.id = r.equipment_id
                  JOIN laboratory l ON l.id = e.lab_id
                  JOIN sys_user u ON u.id = r.applicant_id
                  JOIN sys_role ur ON ur.id = u.role_id
                  LEFT JOIN sys_user rv ON rv.id = r.reviewer_id
                  LEFT JOIN sys_user cb ON cb.id = r.cancelled_by
                  LEFT JOIN sys_user ns ON ns.id = r.no_show_by
                  LEFT JOIN usage_record urc ON urc.reservation_id = r.id
                 WHERE r.id = ?
                """, id);
        return list.isEmpty() ? null : toVo(list.get(0));
    }

    public Map<String, Object> lockReservation(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM reservation WHERE id = ? FOR UPDATE", id);
        if (list.isEmpty()) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "预约不存在");
        return list.get(0);
    }

    private Map<String, Object> findEquipment(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, status FROM equipment WHERE id = ?", id);
        return list.isEmpty() ? null : list.get(0);
    }

    private Map<String, Object> toVo(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("reservationNo", r.get("reservation_no"));
        m.put("equipmentId", r.get("equipment_id"));
        m.put("equipmentCode", r.get("equipment_code"));
        m.put("equipmentName", r.get("equipment_name"));
        m.put("labName", r.get("lab_name"));
        m.put("applicantId", r.get("applicant_id"));
        m.put("applicantName", r.get("applicant_name"));
        m.put("applicantRoleCode", r.get("applicant_role_code"));
        m.put("startTime", ts(r.get("start_time")));
        m.put("endTime", ts(r.get("end_time")));
        m.put("purpose", r.get("purpose"));
        m.put("status", r.get("status"));
        Object occupies = r.get("occupies");
        boolean occ;
        if (occupies instanceof Boolean b) occ = b;
        else if (occupies instanceof Number n) occ = n.intValue() == 1;
        else occ = occupies != null && !"0".equals(String.valueOf(occupies));
        m.put("occupies", occ);
        m.put("reviewerId", r.get("reviewer_id"));
        m.put("reviewerName", r.get("reviewer_name"));
        m.put("reviewedAt", ts(r.get("reviewed_at")));
        m.put("reviewComment", r.get("review_comment"));
        m.put("cancelledBy", r.get("cancelled_by"));
        m.put("cancelledByName", r.get("cancelled_by_name"));
        m.put("cancelledAt", ts(r.get("cancelled_at")));
        m.put("cancelReason", r.get("cancel_reason"));
        m.put("noShowBy", r.get("no_show_by"));
        m.put("noShowByName", r.get("no_show_by_name"));
        m.put("noShowAt", ts(r.get("no_show_at")));
        m.put("noShowNote", r.get("no_show_note"));
        m.put("usageRecordId", r.get("usage_record_id"));
        m.put("createdAt", ts(r.get("created_at")));
        return m;
    }

    private static String ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(DTF);
        return String.valueOf(o);
    }

    private static LocalDateTime parseDt(String s, String field) {
        try {
            return LocalDateTime.parse(s, DTF);
        } catch (Exception e) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, field + " 格式错误，应为 yyyy-MM-dd HH:mm:ss");
        }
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

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
