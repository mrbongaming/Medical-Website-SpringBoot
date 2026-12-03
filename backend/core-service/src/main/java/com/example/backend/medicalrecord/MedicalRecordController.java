package com.example.backend.medicalrecord;

import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import com.example.backend.appointment.repository.AppointmentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/medical-records")
public class MedicalRecordController {
    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;
    private final AppointmentRepository appointments;

    public MedicalRecordController(JdbcTemplate jdbc, UserAccountRepository users,
            AppointmentRepository appointments) {
        this.jdbc = jdbc;
        this.users = users;
        this.appointments = appointments;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> forCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        UserAccount account = users.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String role = jwt.getClaimAsString("role");
        String condition;
        Object[] parameters;
        if ("PATIENT".equals(role) && "patient".equals(account.getRole())) {
            condition = "r.patient_user_id = ? and r.finalized = true";
            parameters = new Object[] { account.getId() };
        } else if ("DOCTOR".equals(role) && "doctor".equals(account.getRole())
                && account.getDoctor() != null) {
            condition = """
                    (r.doctor_id = ? or (r.finalized = true and exists (
                        select 1 from appointments assigned
                        where assigned.booked_by_user_id = r.patient_user_id
                          and assigned.doctor_id = ?
                          and assigned.status in ('confirmed', 'completed', 'absent')
                    )))
                    """;
            String doctorId = account.getDoctor().getId();
            parameters = new Object[] { doctorId, doctorId };
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Không có quyền xem hồ sơ bệnh án.");
        }
        String sql = """
                select r.id, r.appointment_id, r.patient_user_id, patient.name as patient_name,
                       r.branch_id, r.doctor_id, r.record_date, r.symptoms, r.diagnosis,
                       r.notes, r.follow_up_date, r.finalized, r.purchase_choice
                from medical_records r
                join user_accounts patient on patient.id = r.patient_user_id
                where %s
                order by r.record_date desc, r.id desc
                """.formatted(condition);
        var records = jdbc.query(sql, (rs, index) -> {
            String recordId = rs.getString("id");
            var followUp = rs.getDate("follow_up_date");
            return new MedicalRecordResponse(
                    recordId,
                    rs.getString("appointment_id"),
                    rs.getString("patient_user_id"),
                    rs.getString("patient_name"),
                    rs.getString("branch_id"),
                    rs.getString("doctor_id"),
                    rs.getDate("record_date").toLocalDate(),
                    rs.getString("symptoms"),
                    rs.getString("diagnosis"),
                    rs.getString("notes"),
                    followUp == null ? null : followUp.toLocalDate(),
                    rs.getBoolean("finalized"),
                    rs.getString("purchase_choice"),
                    List.of());
        }, parameters);
        return records.stream().map(record -> new MedicalRecordResponse(
                record.id(), record.appointmentId(), record.patientId(), record.patientName(),
                record.branchId(), record.doctorId(), record.date(), record.symptoms(),
                record.diagnosis(), record.notes(), record.followUp(), record.finalized(),
                record.purchaseChoice(), prescription(record.id()))).toList();
    }

    private List<PrescriptionItemResponse> prescription(String recordId) {
        return jdbc.query("""
                select item.medicine_id, coalesce(item.medicine_name, medicine.name) as name,
                       coalesce(item.medicine_unit, medicine.unit) as unit,
                       item.quantity, item.dosage, item.route, item.frequency,
                       item.duration, item.instructions
                from prescriptions prescription
                join prescription_items item on item.prescription_id = prescription.id
                left join medicines medicine on medicine.id = item.medicine_id
                where prescription.medical_record_id = ?
                order by item.id
                """, (rs, index) -> new PrescriptionItemResponse(
                rs.getString("medicine_id"), rs.getString("name"), rs.getString("unit"),
                rs.getInt("quantity"), rs.getString("dosage"), rs.getString("route"),
                rs.getString("frequency"), rs.getString("duration"),
                rs.getString("instructions")), recordId);
    }

    @PutMapping("/appointment/{appointmentId}")
    @Transactional
    public ResponseEntity<Void> save(@PathVariable String appointmentId, @RequestBody SaveRecordRequest input,
            @AuthenticationPrincipal Jwt jwt) {
        var doctor = users.findById(jwt.getSubject())
                .filter(user -> user.isActive() && "doctor".equals(user.getRole())
                        && "DOCTOR".equals(jwt.getClaimAsString("role")) && user.getDoctor() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        var appointment = appointments.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (appointment.getDoctor() == null
                || !appointment.getDoctor().getId().equals(doctor.getDoctor().getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (!"confirmed".equals(appointment.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch không còn ở trạng thái khám.");
        Integer received = jdbc.queryForObject("""
                select count(*) from bills where appointment_id = ? and received_at is not null
                """, Integer.class, appointmentId);
        if (received == null || received == 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bệnh nhân chưa được tiếp nhận.");
        if (input.finalized() && (input.symptoms() == null || input.symptoms().isBlank()
                || input.diagnosis() == null || input.diagnosis().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cần nhập triệu chứng và chẩn đoán trước khi hoàn tất.");
        if (input.followUp() != null && !input.followUp().isAfter(appointment.getAppointmentDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày tái khám phải sau ngày khám.");
        int updated = jdbc.update("""
                update medical_records
                set symptoms = ?, diagnosis = ?, notes = ?, follow_up_date = ?,
                    finalized = ?, version = version + 1
                where appointment_id = ? and doctor_id = ? and finalized = false
                """, input.symptoms(), input.diagnosis(), input.notes(), input.followUp(),
                input.finalized(), appointmentId, doctor.getDoctor().getId());
        if (updated == 0) {
            Integer existing = jdbc.queryForObject("""
                    select count(*) from medical_records where appointment_id = ?
                    """, Integer.class, appointmentId);
            if (existing != null && existing > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Hồ sơ đã hoàn tất hoặc không thuộc bác sĩ phụ trách.");
            jdbc.update("""
                    insert into medical_records (id, appointment_id, patient_user_id, branch_id,
                        doctor_id, record_date, symptoms, diagnosis, notes, follow_up_date, finalized)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, "rec-" + UUID.randomUUID(), appointmentId, appointment.getBookedBy().getId(),
                    appointment.getBranch().getId(), doctor.getDoctor().getId(),
                    appointment.getAppointmentDate(), input.symptoms(), input.diagnosis(),
                    input.notes(), input.followUp(), input.finalized());
        }
        if (input.finalized()) {
            jdbc.update("""
                    update appointments set status = 'completed', version = version + 1
                    where id = ? and status = 'confirmed'
                    """, appointmentId);
        }
        return ResponseEntity.noContent().build();
    }

    public record MedicalRecordResponse(
            String id, String appointmentId, String patientId, String patientName,
            String branchId, String doctorId, LocalDate date, String symptoms,
            String diagnosis, String notes, LocalDate followUp, boolean finalized,
            String purchaseChoice, List<PrescriptionItemResponse> prescription) {}

    public record PrescriptionItemResponse(
            String medicineId, String name, String unit, int quantity, String dosage,
            String route, String frequency, String duration, String instructions) {}

    public record SaveRecordRequest(
            String symptoms, String diagnosis, String notes, LocalDate followUp,
            boolean finalized) {}
}
