package com.labbooking.user;

import com.labbooking.common.BizException;
import com.labbooking.common.ErrorCodes;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class LabQueryService {
    private final JdbcTemplate jdbc;

    public LabQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> laboratories(String status) {
        if (status != null && !status.isBlank() && !"OPEN".equals(status) && !"CLOSED".equals(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "status 取值不合法");
        }
        List<Map<String, Object>> rows;
        if (status == null || status.isBlank()) {
            rows = jdbc.queryForList("SELECT id, lab_code, lab_name, location, department_id, status FROM laboratory ORDER BY id");
        } else {
            rows = jdbc.queryForList("SELECT id, lab_code, lab_name, location, department_id, status FROM laboratory WHERE status = ? ORDER BY id", status);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("labCode", r.get("lab_code"));
            m.put("labName", r.get("lab_name"));
            m.put("location", r.get("location"));
            m.put("departmentId", r.get("department_id"));
            m.put("status", r.get("status"));
            out.add(m);
        }
        return out;
    }
}
