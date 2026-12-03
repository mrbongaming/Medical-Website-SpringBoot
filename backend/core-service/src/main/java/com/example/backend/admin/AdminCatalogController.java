package com.example.backend.admin;

import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/admin/catalog")
public class AdminCatalogController {
    private static final List<String> ENTITIES = List.of(
            "branches", "specialties", "departments", "doctors", "packages", "schedules");
    private final JdbcTemplate jdbc;
    private final UserAccountRepository accounts;
    private final AuditLogService audit;
    private final ObjectMapper json;

    public AdminCatalogController(JdbcTemplate jdbc, UserAccountRepository accounts,
            AuditLogService audit, ObjectMapper json) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.audit = audit;
        this.json = json;
    }

    @GetMapping
    public Map<String, List<Map<String, Object>>> all(@AuthenticationPrincipal Jwt jwt) {
        String scope = scope(jwt);
        var result = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (String entity : ENTITIES) result.put(entity, list(entity, scope));
        return result;
    }

    @PostMapping("/{entity}")
    @Transactional
    public Map<String, String> create(@AuthenticationPrincipal Jwt jwt, @PathVariable String entity,
            @RequestBody Map<String, Object> values) {
        return save(jwt, entity, null, values);
    }

    @PutMapping("/{entity}/{id}")
    @Transactional
    public Map<String, String> update(@AuthenticationPrincipal Jwt jwt, @PathVariable String entity,
            @PathVariable String id, @RequestBody Map<String, Object> values) {
        return save(jwt, entity, id, values);
    }

    @DeleteMapping("/{entity}/{id}")
    @Transactional
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String entity,
            @PathVariable String id) {
        String scope = scope(jwt);
        String table = table(entity);
        Map<String, Object> old = existing(table, id);
        String branchId = branchOf(entity, old);
        authorize(entity, scope, branchId, true);
        try {
            if ("packages".equals(entity)) jdbc.update("delete from package_branches where package_id = ?", id);
            jdbc.update("delete from " + table + " where id = ?", id);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dữ liệu đã có liên kết. Hãy ngừng hoạt động thay vì xóa.", exception);
        }
        audit.record(jwt, "remove", "catalog", entity, id, branchId, "Xóa danh mục");
    }

    private Map<String, String> save(Jwt jwt, String entity, String id, Map<String, Object> values) {
        String scope = scope(jwt);
        String table = table(entity);
        if (values == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Map<String, Object> old = id == null ? null : existing(table, id);
        String branchId = branchOf(entity, values);
        if ("branches".equals(entity) && old != null) branchId = id;
        if (old != null && !"branches".equals(entity)
                && !"specialties".equals(entity) && !"packages".equals(entity)
                && !java.util.Objects.equals(branchId, branchOf(entity, old)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể chuyển dữ liệu sang cơ sở khác.");
        authorize(entity, scope, branchId, old != null);
        if (!"branches".equals(entity) && !"specialties".equals(entity) && !"packages".equals(entity)
                && jdbc.queryForObject("select count(*) from branches where id = ? and active = true",
                        Integer.class, branchId) == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cơ sở không hoạt động.");
        String savedId = id == null ? UUID.randomUUID().toString() : id;
        if ("branches".equals(entity)) branchId = savedId;
        try {
            switch (entity) {
                case "branches" -> saveBranch(savedId, values, old, scope);
                case "specialties" -> saveSpecialty(savedId, values, old);
                case "departments" -> saveDepartment(savedId, values, old);
                case "doctors" -> saveDoctor(savedId, values, old, scope);
                case "packages" -> savePackage(savedId, values, old);
                case "schedules" -> saveSchedule(savedId, values, old);
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            }
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dữ liệu bị trùng hoặc đang được sử dụng.", exception);
        } catch (DateTimeException | NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ngày, giờ hoặc số không hợp lệ.", exception);
        }
        audit.record(jwt, "save", "catalog", entity, savedId, branchId,
                old == null ? "Tạo danh mục" : "Cập nhật danh mục");
        return Map.of("id", savedId);
    }

    private List<Map<String, Object>> list(String entity, String scope) {
        return switch (entity) {
            case "branches" -> jdbc.query("select * from branches where (? is null or id = ?) order by name",
                    (rs, i) -> branch(rs), scope, scope);
            case "specialties" -> jdbc.query("select * from specialties order by name",
                    (rs, i) -> map("id", rs.getString("id"), "name", rs.getString("name"),
                            "active", rs.getBoolean("active")));
            case "departments" -> jdbc.query("select * from departments where (? is null or branch_id = ?) order by name",
                    (rs, i) -> map("id", rs.getString("id"), "name", rs.getString("name"),
                            "branchId", rs.getString("branch_id"), "specialtyId", rs.getString("specialty_id"),
                            "active", rs.getBoolean("active")), scope, scope);
            case "doctors" -> jdbc.query("select * from doctors where (? is null or branch_id = ?) order by name",
                    (rs, i) -> doctor(rs), scope, scope);
            case "packages" -> jdbc.query("select * from exam_packages order by name",
                    (rs, i) -> examPackage(rs));
            case "schedules" -> jdbc.query("select * from doctor_availability_rules where (? is null or branch_id = ?) order by doctor_id, day_of_week, start_time",
                    (rs, i) -> schedule(rs), scope, scope);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
    }

    private Map<String, Object> branch(ResultSet rs) throws SQLException {
        var row = details(rs);
        row.put("id", rs.getString("id"));
        row.put("slug", rs.getString("slug"));
        row.put("name", rs.getString("name"));
        row.put("address", rs.getString("address"));
        row.put("phone", rs.getString("phone"));
        row.put("image", rs.getString("image"));
        row.put("hours", rs.getString("hours"));
        row.put("description", rs.getString("description"));
        row.put("serviceHours", map("open", rs.getTime("service_open").toLocalTime().toString(),
                "close", rs.getTime("service_close").toLocalTime().toString()));
        row.put("insuranceContract", rs.getBoolean("insurance_contract"));
        row.put("active", rs.getBoolean("active"));
        return row;
    }

    private Map<String, Object> doctor(ResultSet rs) throws SQLException {
        var row = details(rs);
        row.put("id", rs.getString("id"));
        row.put("slug", rs.getString("slug"));
        row.put("name", rs.getString("name"));
        row.put("branchId", rs.getString("branch_id"));
        row.put("departmentId", rs.getString("department_id"));
        row.put("specialtyId", rs.getString("specialty_id"));
        row.put("experience", rs.getInt("experience"));
        row.put("qualification", rs.getString("qualification"));
        row.put("contactPhone", rs.getString("contact_phone"));
        row.put("image", rs.getString("image"));
        row.put("bio", rs.getString("bio"));
        row.put("price", rs.getBigDecimal("price"));
        row.put("active", rs.getBoolean("active"));
        return row;
    }

    private Map<String, Object> examPackage(ResultSet rs) throws SQLException {
        var row = details(rs);
        String id = rs.getString("id");
        row.put("id", id);
        row.put("slug", rs.getString("slug"));
        row.put("name", rs.getString("name"));
        row.put("specialtyId", rs.getString("specialty_id"));
        row.put("price", rs.getBigDecimal("price"));
        row.put("contents", rs.getString("contents"));
        row.put("active", rs.getBoolean("active"));
        row.put("branchIds", jdbc.query("select branch_id from package_branches where package_id = ?",
                (other, i) -> other.getString(1), id));
        return row;
    }

    private Map<String, Object> schedule(ResultSet rs) throws SQLException {
        var row = map("id", rs.getString("id"), "branchId", rs.getString("branch_id"),
                "doctorId", rs.getString("doctor_id"), "weekdays", List.of(rs.getInt("day_of_week")),
                "startTime", rs.getTime("start_time").toLocalTime().toString(),
                "endTime", rs.getTime("end_time").toLocalTime().toString(),
                "slotMinutes", rs.getInt("slot_minutes"), "active", rs.getBoolean("active"));
        row.put("effectiveFrom", rs.getDate("effective_from") == null ? "" : rs.getDate("effective_from").toString());
        row.put("effectiveTo", rs.getDate("effective_to") == null ? "" : rs.getDate("effective_to").toString());
        return row;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> details(ResultSet rs) throws SQLException {
        String value = rs.getString("details");
        if (value == null || value.isBlank()) return new LinkedHashMap<>();
        try {
            return new LinkedHashMap<>(json.readValue(value, Map.class));
        } catch (JacksonException exception) {
            throw new SQLException("Invalid catalog details JSON", exception);
        }
    }

    private void saveBranch(String id, Map<String, Object> v, Map<String, Object> old, String scope) {
        requireText(v, "name"); requireText(v, "address"); requireText(v, "phone");
        var hours = nested(v, "serviceHours");
        String open = text(hours, "open", "07:30");
        String close = text(hours, "close", "17:00");
        if (!LocalTime.parse(open).isBefore(LocalTime.parse(close)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ tiếp nhận không hợp lệ.");
        if (scope != null && old != null && (
                bool(v, "active") != Boolean.TRUE.equals(old.get("active"))
                || !open.equals(String.valueOf(old.get("service_open")).substring(0, 5))
                || !close.equals(String.valueOf(old.get("service_close")).substring(0, 5))
                || bool(v, "insuranceContract") != Boolean.TRUE.equals(old.get("insurance_contract")))) {
            // Branch admins may change contact and description, not operating status or schedule.
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        String slug = old == null ? id : String.valueOf(old.get("slug"));
        String name = text(v, "name", "").trim();
        String address = text(v, "address", "").trim();
        String phone = text(v, "phone", "").trim();
        String image = text(v, "image", "");
        String description = text(v, "description", "");
        String hoursLabel = "Thứ 2 – Chủ nhật · " + open + " – " + close;
        String detail = json(v);
        if (old == null) jdbc.update("""
                insert into branches (id, slug, name, address, phone, image, hours,
                    description, service_open, service_close, insurance_contract, active, details)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, slug, name, address, phone, image, hoursLabel, description,
                open, close, bool(v, "insuranceContract"), bool(v, "active"), detail);
        else jdbc.update("""
                update branches set name = ?, address = ?, phone = ?, image = ?, hours = ?,
                    description = ?, service_open = ?, service_close = ?, insurance_contract = ?,
                    active = ?, details = ? where id = ?
                """, name, address, phone, image, hoursLabel, description, open, close,
                bool(v, "insuranceContract"), bool(v, "active"), detail, id);
    }

    private void saveSpecialty(String id, Map<String, Object> v, Map<String, Object> old) {
        requireText(v, "name");
        if (old == null) jdbc.update("insert into specialties (id, name, active) values (?, ?, ?)",
                id, text(v, "name", "").trim(), bool(v, "active"));
        else jdbc.update("update specialties set name = ?, active = ? where id = ?",
                text(v, "name", "").trim(), bool(v, "active"), id);
    }

    private void saveDepartment(String id, Map<String, Object> v, Map<String, Object> old) {
        requireText(v, "name"); requireText(v, "branchId"); requireText(v, "specialtyId");
        if (old == null) jdbc.update("insert into departments (id, branch_id, specialty_id, name, active) values (?, ?, ?, ?, ?)",
                id, v.get("branchId"), v.get("specialtyId"), v.get("name"), bool(v, "active"));
        else jdbc.update("update departments set specialty_id = ?, name = ?, active = ? where id = ?",
                v.get("specialtyId"), v.get("name"), bool(v, "active"), id);
    }

    private void saveDoctor(String id, Map<String, Object> v, Map<String, Object> old, String scope) {
        requireText(v, "name"); requireText(v, "branchId"); requireText(v, "departmentId");
        String departmentId = text(v, "departmentId", "");
        String specialtyId = jdbc.query("select specialty_id from departments where id = ? and branch_id = ? and active = true",
                rs -> rs.next() ? rs.getString(1) : null, departmentId, v.get("branchId"));
        if (specialtyId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoa/phòng không hợp lệ.");
        BigDecimal price = scope != null
                ? old == null ? new BigDecimal("200000") : (BigDecimal) old.get("price")
                : new BigDecimal(text(v, "price", "0"));
        if (price.signum() <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phí khám không hợp lệ.");
        String slug = old == null ? id : String.valueOf(old.get("slug"));
        String details = json(v);
        if (old == null) jdbc.update("""
                insert into doctors (id, slug, name, branch_id, department_id, specialty_id,
                    experience, qualification, contact_phone, image, bio, price, active, details)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, slug, v.get("name"), v.get("branchId"), departmentId, specialtyId,
                number(v, "experience"), v.get("qualification"), v.get("contactPhone"),
                v.get("image"), v.get("bio"), price, bool(v, "active"), details);
        else jdbc.update("""
                update doctors set name = ?, department_id = ?, specialty_id = ?, experience = ?,
                    qualification = ?, contact_phone = ?, image = ?, bio = ?, price = ?,
                    active = ?, details = ?, version = version + 1 where id = ?
                """, v.get("name"), departmentId, specialtyId, number(v, "experience"),
                v.get("qualification"), v.get("contactPhone"), v.get("image"), v.get("bio"),
                price, bool(v, "active"), details, id);
    }

    private void savePackage(String id, Map<String, Object> v, Map<String, Object> old) {
        requireText(v, "name"); requireText(v, "specialtyId");
        var price = new BigDecimal(text(v, "price", "0"));
        if (price.signum() <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giá gói không hợp lệ.");
        String slug = old == null ? id : String.valueOf(old.get("slug"));
        if (old == null) jdbc.update("""
                insert into exam_packages (id, slug, name, specialty_id, price, contents, active, details)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, slug, v.get("name"), v.get("specialtyId"), price,
                v.get("contents"), bool(v, "active"), json(v));
        else jdbc.update("""
                update exam_packages set name = ?, specialty_id = ?, price = ?, contents = ?,
                    active = ?, details = ? where id = ?
                """, v.get("name"), v.get("specialtyId"), price, v.get("contents"),
                bool(v, "active"), json(v), id);
        jdbc.update("delete from package_branches where package_id = ?", id);
        for (Object branchId : list(v, "branchIds"))
            jdbc.update("insert into package_branches (package_id, branch_id) values (?, ?)", id, branchId);
    }

    private void saveSchedule(String id, Map<String, Object> v, Map<String, Object> old) {
        requireText(v, "branchId"); requireText(v, "doctorId");
        var days = list(v, "weekdays");
        if (days.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chọn ít nhất một ngày.");
        String start = text(v, "startTime", "");
        String end = text(v, "endTime", "");
        if (!LocalTime.parse(start).isBefore(LocalTime.parse(end)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ làm việc không hợp lệ.");
        int slot = number(v, "slotMinutes");
        if (!List.of(15, 20, 30, 45, 60).contains(slot))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thời lượng lượt khám không hợp lệ.");
        if (jdbc.queryForObject("select count(*) from doctors where id = ? and branch_id = ? and active = true",
                Integer.class, v.get("doctorId"), v.get("branchId")) == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bác sĩ không hợp lệ.");
        if (old != null) jdbc.update("delete from doctor_availability_rules where id = ?", id);
        int index = 0;
        for (Object day : days) {
            int weekday = Integer.parseInt(String.valueOf(day));
            if (weekday < 1 || weekday > 7) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            jdbc.update("""
                    insert into doctor_availability_rules
                        (id, branch_id, doctor_id, day_of_week, start_time, end_time,
                         slot_minutes, effective_from, effective_to, active)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, index++ == 0 ? id : UUID.randomUUID().toString(), v.get("branchId"),
                    v.get("doctorId"), weekday, start, end, slot,
                    date(v, "effectiveFrom"), date(v, "effectiveTo"), bool(v, "active"));
        }
    }

    private String scope(Jwt jwt) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var account = accounts.findById(jwt.getSubject()).filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String role = jwt.getClaimAsString("role");
        if ("SUPER_ADMIN".equals(role) && "superAdmin".equals(account.getRole())) return null;
        if ("BRANCH_ADMIN".equals(role) && "branchAdmin".equals(account.getRole())
                && account.getBranch() != null) return account.getBranch().getId();
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private void authorize(String entity, String scope, String branchId, boolean existing) {
        if (scope == null) return;
        if (List.of("specialties", "packages").contains(entity)
                || ("branches".equals(entity) && !existing)
                || !scope.equals(branchId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private Map<String, Object> existing(String table, String id) {
        var rows = jdbc.queryForList("select * from " + table + " where id = ?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows.getFirst();
    }

    private static String table(String entity) {
        if (!ENTITIES.contains(entity)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return switch (entity) {
            case "packages" -> "exam_packages";
            case "schedules" -> "doctor_availability_rules";
            default -> entity;
        };
    }

    private static String branchOf(String entity, Map<String, Object> row) {
        if ("branches".equals(entity)) return row.get("id") == null ? null : String.valueOf(row.get("id"));
        if ("specialties".equals(entity) || "packages".equals(entity)) return null;
        Object value = row.containsKey("branchId") ? row.get("branchId") : row.get("branch_id");
        return value == null ? null : String.valueOf(value);
    }

    private static Map<String, Object> map(Object... values) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < values.length; i += 2) result.put(String.valueOf(values[i]), values[i + 1]);
        return result;
    }

    private static void requireText(Map<String, Object> row, String key) {
        if (text(row, key, "").isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " không được để trống.");
    }

    private static String text(Map<String, Object> row, String key, String fallback) {
        Object value = row.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean bool(Map<String, Object> row, String key) {
        return !Boolean.FALSE.equals(row.get(key));
    }

    private static int number(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null || String.valueOf(value).isBlank() ? 0 : Integer.parseInt(String.valueOf(value));
    }

    private static LocalDate date(Map<String, Object> row, String key) {
        String value = text(row, key, "");
        return value.isBlank() ? null : LocalDate.parse(value);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof List<?> values ? new ArrayList<>((List<Object>) values) : List.of();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> nested(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Map<?, ?> values ? (Map<String, Object>) values : Map.of();
    }

    private String json(Map<String, Object> value) {
        try {
            return json.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dữ liệu JSON không hợp lệ.", exception);
        }
    }
}
