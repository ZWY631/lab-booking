package com.labbooking.usage;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.*;
import com.labbooking.reservation.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class UsageService {
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final ReservationService reservationService;

    public UsageService(JdbcTemplate jdbc, AuthService authService, ReservationService reservationService) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.reservationService = reservationService;
    }

    @Transactional
    public Map<String, Object> start(LoginUser user, long reservationId, Map<String, Object> body) {
        authService.requireAdmin(user);
        Map<String, Object> resv = reservationService.lockReservation(reservationId);
        if (!"APPROVED".equals(String.valueOf(resv.get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_STATUS, "只有已通过的预约能登记开始使用");
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM usage_record WHERE reservation_id = ?", Integer.class, reservationId);
        if (exists != null && exists > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_DUPLICATE, "该预约已登记开始使用，不能重复登记");
        }
        LocalDateTime start = ((Timestamp) resv.get("start_time")).toLocalDateTime();
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(start.minusMinutes(15))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_TOO_EARLY, "未到登记时间（开始前 15 分钟起可登记）");
        }
        if (now.isAfter(start.plusMinutes(30))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_TOO_LATE, "已超过开始时刻 30 分钟，不能登记开始使用，可登记爽约");
        }
        Long actualUserId = body.get("actualUserId") == null ? ((Number) resv.get("applicant_id")).longValue()
                : Long.valueOf(String.valueOf(body.get("actualUserId")));
        if (jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, actualUserId) == 0) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "实际使用人不存在");
        }
        LocalDateTime actualStart = body.get("actualStartTime") == null ? now
                : LocalDateTime.parse(String.valueOf(body.get("actualStartTime")), DTF);
        if (actualStart.isAfter(now) || actualStart.isBefore(start.minusMinutes(15)) || actualStart.isAfter(start.plusMinutes(30))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_START_INVALID, "实际开始时间不在允许范围内");
        }
        String conditionBefore = body.get("conditionBefore") == null ? "NORMAL" : String.valueOf(body.get("conditionBefore"));
        if (!Set.of("NORMAL", "ABNORMAL").contains(conditionBefore)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "conditionBefore 取值不合法");
        }
        String note = blank(body.get("conditionNote"));
        if ("ABNORMAL".equals(conditionBefore) && (note == null || note.isBlank())) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "设备状况异常时必须填写状况说明");
        }
        String remark = blank(body.get("remark"));
        long equipmentId = ((Number) resv.get("equipment_id")).longValue();
        jdbc.update("""
                INSERT INTO usage_record (reservation_id, equipment_id, actual_user_id, actual_start_time,
                  condition_before, condition_note, start_registered_by, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, reservationId, equipmentId, actualUserId, Timestamp.valueOf(actualStart),
                conditionBefore, note, user.getId(), remark);
        int n = jdbc.update("UPDATE reservation SET status='IN_USE' WHERE id=? AND status='APPROVED'", reservationId);
        if (n == 0) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约状态已变化，请刷新");
        long usageId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return detail(user, usageId);
    }

    @Transactional
    public Map<String, Object> finish(LoginUser user, long reservationId, Map<String, Object> body) {
        authService.requireAdmin(user);
        Map<String, Object> resv = reservationService.lockReservation(reservationId);
        if (!"IN_USE".equals(String.valueOf(resv.get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_STATUS, "只有使用中的预约能登记结束使用");
        }
        List<Map<String, Object>> usageRows = jdbc.queryForList(
                "SELECT * FROM usage_record WHERE reservation_id = ? FOR UPDATE", reservationId);
        if (usageRows.isEmpty()) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "使用记录不存在");
        Map<String, Object> usage = usageRows.get(0);
        if (usage.get("actual_end_time") != null) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_DUPLICATE, "使用记录已登记结束，不能重复登记");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime actualEnd = body.get("actualEndTime") == null ? now
                : LocalDateTime.parse(String.valueOf(body.get("actualEndTime")), DTF);
        LocalDateTime actualStart = ((Timestamp) usage.get("actual_start_time")).toLocalDateTime();
        if (actualEnd.isBefore(actualStart)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_END_INVALID, "实际结束时间不能早于实际开始时间");
        }
        if (actualEnd.isAfter(now)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_END_INVALID, "实际结束时间不能晚于当前时刻");
        }
        String conditionAfter = body.get("conditionAfter") == null ? "NORMAL" : String.valueOf(body.get("conditionAfter"));
        if (!Set.of("NORMAL", "ABNORMAL", "DAMAGED").contains(conditionAfter)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "conditionAfter 取值不合法");
        }
        String note = blank(body.get("conditionNote"));
        if (("ABNORMAL".equals(conditionAfter) || "DAMAGED".equals(conditionAfter)) && (note == null || note.isBlank())) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "设备状况异常或损坏时必须填写状况说明");
        }
        String remark = blank(body.get("remark"));
        jdbc.update("""
                UPDATE usage_record SET actual_end_time=?, condition_after=?, condition_note=COALESCE(?, condition_note),
                       end_registered_by=?, end_registered_at=NOW(), remark=COALESCE(?, remark)
                 WHERE id=? AND actual_end_time IS NULL
                """, Timestamp.valueOf(actualEnd), conditionAfter, note, user.getId(), remark, usage.get("id"));
        int n = jdbc.update("UPDATE reservation SET status='COMPLETED' WHERE id=? AND status='IN_USE'", reservationId);
        if (n == 0) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约状态已变化，请刷新");
        return detail(user, ((Number) usage.get("id")).longValue());
    }

    @Transactional
    public Map<String, Object> noShow(LoginUser user, long reservationId, String note) {
        authService.requireAdmin(user);
        Map<String, Object> resv = reservationService.lockReservation(reservationId);
        if (!"APPROVED".equals(String.valueOf(resv.get("status")))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_STATUS, "只有已通过的预约可以登记爽约");
        }
        LocalDateTime start = ((Timestamp) resv.get("start_time")).toLocalDateTime();
        if (!LocalDateTime.now().isAfter(start.plusMinutes(30))) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.NO_SHOW_TOO_EARLY, "尚未超过开始时刻 30 分钟，不能登记爽约");
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM usage_record WHERE reservation_id = ?", Integer.class, reservationId);
        if (exists != null && exists > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USAGE_DUPLICATE, "该预约已有使用记录，不能登记爽约");
        }
        int n = jdbc.update("""
                UPDATE reservation SET status='NO_SHOW', no_show_by=?, no_show_at=NOW(), no_show_note=?
                 WHERE id=? AND status='APPROVED'
                """, user.getId(), blank(note), reservationId);
        if (n == 0) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.STATE_CHANGED, "预约状态已变化，请刷新");
        return reservationService.detail(user, reservationId);
    }

    public PageResult<Map<String, Object>> page(LoginUser user, Long equipmentId, Long actualUserId,
                                                String startDate, String endDate, Boolean finished,
                                                Integer page, Integer size) {
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (!user.isAdmin()) {
            where.append(" AND r.applicant_id = ? ");
            args.add(user.getId());
        }
        if (equipmentId != null) {
            where.append(" AND ur.equipment_id = ? ");
            args.add(equipmentId);
        }
        if (user.isAdmin() && actualUserId != null) {
            where.append(" AND ur.actual_user_id = ? ");
            args.add(actualUserId);
        }
        if (startDate != null && !startDate.isBlank()) {
            where.append(" AND DATE(ur.actual_start_time) >= ? ");
            args.add(LocalDate.parse(startDate));
        }
        if (endDate != null && !endDate.isBlank()) {
            where.append(" AND DATE(ur.actual_start_time) <= ? ");
            args.add(LocalDate.parse(endDate));
        }
        if (Boolean.TRUE.equals(finished)) {
            where.append(" AND ur.actual_end_time IS NOT NULL ");
        }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM usage_record ur
                  JOIN reservation r ON r.id = ur.reservation_id
                """ + where, Long.class, args.toArray());
        String sql = baseSelect() + where + " ORDER BY ur.actual_start_time DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add(PageParams.offset(p, s));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql, pageArgs.toArray())) {
            list.add(toVo(r));
        }
        return new PageResult<>(list, total == null ? 0 : total, p, s);
    }

    public Map<String, Object> detail(LoginUser user, long id) {
        List<Map<String, Object>> list = jdbc.queryForList(baseSelect() + " WHERE ur.id = ?", id);
        if (list.isEmpty()) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "使用记录不存在");
        Map<String, Object> vo = toVo(list.get(0));
        if (!user.isAdmin() && !Objects.equals(((Number) list.get(0).get("applicant_id")).longValue(), user.getId())) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN_OTHER, "无权访问他人数据");
        }
        return vo;
    }

    private String baseSelect() {
        return """
                SELECT ur.*, r.reservation_no, r.applicant_id, r.start_time AS reservation_start_time,
                       r.end_time AS reservation_end_time, r.status AS reservation_status,
                       e.equipment_code, e.equipment_name,
                       au.real_name AS actual_user_name, ap.real_name AS applicant_name,
                       sr.real_name AS start_registered_by_name, er.real_name AS end_registered_by_name
                  FROM usage_record ur
                  JOIN reservation r ON r.id = ur.reservation_id
                  JOIN equipment e ON e.id = ur.equipment_id
                  JOIN sys_user au ON au.id = ur.actual_user_id
                  JOIN sys_user ap ON ap.id = r.applicant_id
                  JOIN sys_user sr ON sr.id = ur.start_registered_by
                  LEFT JOIN sys_user er ON er.id = ur.end_registered_by
                """;
    }

    private Map<String, Object> toVo(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("reservationId", r.get("reservation_id"));
        m.put("reservationNo", r.get("reservation_no"));
        m.put("equipmentId", r.get("equipment_id"));
        m.put("equipmentCode", r.get("equipment_code"));
        m.put("equipmentName", r.get("equipment_name"));
        m.put("applicantId", r.get("applicant_id"));
        m.put("applicantName", r.get("applicant_name"));
        m.put("reservationStartTime", ts(r.get("reservation_start_time")));
        m.put("reservationEndTime", ts(r.get("reservation_end_time")));
        m.put("actualUserId", r.get("actual_user_id"));
        m.put("actualUserName", r.get("actual_user_name"));
        m.put("actualStartTime", ts(r.get("actual_start_time")));
        m.put("actualEndTime", ts(r.get("actual_end_time")));
        m.put("conditionBefore", r.get("condition_before"));
        m.put("conditionAfter", r.get("condition_after"));
        m.put("conditionNote", r.get("condition_note"));
        m.put("startRegisteredBy", r.get("start_registered_by"));
        m.put("startRegisteredByName", r.get("start_registered_by_name"));
        m.put("startRegisteredAt", ts(r.get("start_registered_at")));
        m.put("endRegisteredBy", r.get("end_registered_by"));
        m.put("endRegisteredByName", r.get("end_registered_by_name"));
        m.put("endRegisteredAt", ts(r.get("end_registered_at")));
        m.put("remark", r.get("remark"));
        m.put("reservationStatus", r.get("reservation_status"));
        return m;
    }

    private static String ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(DTF);
        return String.valueOf(o);
    }

    private static String blank(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
