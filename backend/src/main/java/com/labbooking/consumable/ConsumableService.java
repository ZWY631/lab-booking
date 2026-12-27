package com.labbooking.consumable;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.common.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ConsumableService {
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public ConsumableService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    public List<Map<String, Object>> categories() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT id, category_name, description FROM consumable_category ORDER BY id")) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("categoryName", r.get("category_name"));
            m.put("description", r.get("description"));
            out.add(m);
        }
        return out;
    }

    public PageResult<Map<String, Object>> page(LoginUser user, String keyword, Long categoryId, String status,
                                                Boolean warningOnly, Integer page, Integer size) {
        if (Boolean.TRUE.equals(warningOnly)) authService.requireAdmin(user);
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (c.consumable_code LIKE ? OR c.consumable_name LIKE ? OR IFNULL(c.specification,'') LIKE ?) ");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (categoryId != null) {
            where.append(" AND c.category_id = ? ");
            args.add(categoryId);
        }
        if (user.isApplicant()) {
            where.append(" AND c.status = 'ACTIVE' ");
        } else if (status != null && !status.isBlank()) {
            where.append(" AND c.status = ? ");
            args.add(status);
        }
        if (Boolean.TRUE.equals(warningOnly)) {
            where.append(" AND c.status = 'ACTIVE' AND c.stock_qty <= c.warning_threshold ");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM consumable c" + where, Long.class, args.toArray());
        String sql = """
                SELECT c.*, cat.category_name FROM consumable c
                  LEFT JOIN consumable_category cat ON cat.id = c.category_id
                """ + where + " ORDER BY c.id LIMIT ? OFFSET ?";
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
        if (r == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "耗材不存在");
        return toVo(r);
    }

    @Transactional
    public Map<String, Object> create(LoginUser user, Map<String, Object> body) {
        authService.requireAdmin(user);
        String code = req(body, "consumableCode");
        String name = req(body, "consumableName");
        String unit = req(body, "unit");
        String specification = opt(body, "specification");
        Long categoryId = longOrNull(body.get("categoryId"));
        String location = opt(body, "location");
        BigDecimal threshold = body.get("warningThreshold") == null ? BigDecimal.ZERO : bd(body.get("warningThreshold"));
        if (threshold.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "预警阈值不能小于 0");
        }
        String remark = opt(body, "remark");
        if (codeExists(code, null)) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.CONSUMABLE_CODE_EXISTS, "耗材编号已存在");
        if (categoryId != null && !categoryExists(categoryId)) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "分类不存在");
        }
        jdbc.update("""
                INSERT INTO consumable (consumable_code, consumable_name, specification, unit, category_id, location, stock_qty, warning_threshold, remark)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)
                """, code, name, specification, unit, categoryId, location, threshold, remark);
        long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> update(LoginUser user, long id, Map<String, Object> body) {
        authService.requireAdmin(user);
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "耗材不存在");
        String code = req(body, "consumableCode");
        String name = req(body, "consumableName");
        String unit = req(body, "unit");
        String specification = opt(body, "specification");
        Long categoryId = longOrNull(body.get("categoryId"));
        String location = opt(body, "location");
        BigDecimal threshold = body.get("warningThreshold") == null ? BigDecimal.ZERO : bd(body.get("warningThreshold"));
        if (threshold.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "预警阈值不能小于 0");
        }
        String remark = opt(body, "remark");
        if (codeExists(code, id)) throw new BizException(HttpStatus.CONFLICT, ErrorCodes.CONSUMABLE_CODE_EXISTS, "耗材编号已存在");
        if (categoryId != null && !categoryExists(categoryId)) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "分类不存在");
        }
        jdbc.update("""
                UPDATE consumable SET consumable_code=?, consumable_name=?, specification=?, unit=?, category_id=?,
                       location=?, warning_threshold=?, remark=? WHERE id=?
                """, code, name, specification, unit, categoryId, location, threshold, remark, id);
        return detail(id);
    }

    @Transactional
    public void updateStatus(LoginUser user, long id, String status) {
        authService.requireAdmin(user);
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "状态取值不合法");
        }
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "耗材不存在");
        jdbc.update("UPDATE consumable SET status = ? WHERE id = ?", status, id);
    }

    @Transactional
    public void delete(LoginUser user, long id) {
        authService.requireAdmin(user);
        if (find(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "耗材不存在");
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM stock_transaction WHERE consumable_id = ?", Integer.class, id);
        if (c != null && c > 0) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.CONSUMABLE_HAS_TXN, "耗材有出入库流水，不能删除，请改为停用");
        }
        jdbc.update("DELETE FROM consumable WHERE id = ?", id);
    }

    public Map<String, Object> find(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT c.*, cat.category_name FROM consumable c
                  LEFT JOIN consumable_category cat ON cat.id = c.category_id WHERE c.id = ?
                """, id);
        return list.isEmpty() ? null : list.get(0);
    }

    private boolean codeExists(String code, Long exclude) {
        Integer c = exclude == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM consumable WHERE consumable_code = ?", Integer.class, code)
                : jdbc.queryForObject("SELECT COUNT(*) FROM consumable WHERE consumable_code = ? AND id <> ?", Integer.class, code, exclude);
        return c != null && c > 0;
    }

    private boolean categoryExists(long id) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM consumable_category WHERE id = ?", Integer.class, id);
        return c != null && c > 0;
    }

    private Map<String, Object> toVo(Map<String, Object> r) {
        BigDecimal stock = (BigDecimal) r.get("stock_qty");
        BigDecimal threshold = (BigDecimal) r.get("warning_threshold");
        boolean warning = "ACTIVE".equals(String.valueOf(r.get("status"))) && stock.compareTo(threshold) <= 0;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("consumableCode", r.get("consumable_code"));
        m.put("consumableName", r.get("consumable_name"));
        m.put("specification", r.get("specification"));
        m.put("unit", r.get("unit"));
        m.put("categoryId", r.get("category_id"));
        m.put("categoryName", r.get("category_name"));
        m.put("location", r.get("location"));
        m.put("stockQty", stock);
        m.put("warningThreshold", threshold);
        m.put("warning", warning);
        m.put("status", r.get("status"));
        m.put("remark", r.get("remark"));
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
        if (v == null || String.valueOf(v).isBlank()) throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, key + " 不能为空");
        return String.valueOf(v).trim();
    }

    private static String opt(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) return null;
        return String.valueOf(v).trim();
    }

    private static Long longOrNull(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Long.valueOf(String.valueOf(o));
    }

    private static BigDecimal bd(Object o) {
        BigDecimal q = new BigDecimal(String.valueOf(o)); if (q.scale() > 2) throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "预警阈值最多两位小数"); return q;
    }
}
