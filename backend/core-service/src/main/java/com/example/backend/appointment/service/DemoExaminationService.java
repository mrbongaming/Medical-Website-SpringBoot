package com.example.backend.appointment.service;

import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DemoExaminationService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final UserAccountRepository users;
    private final DoctorRepository doctors;
    private final DoctorAvailabilityService availability;
    private final JdbcTemplate jdbc;

    public DemoExaminationService(UserAccountRepository users, DoctorRepository doctors,
            DoctorAvailabilityService availability, JdbcTemplate jdbc) {
        this.users = users;
        this.doctors = doctors;
        this.availability = availability;
        this.jdbc = jdbc;
    }

    @Transactional
    public String create(Jwt jwt) {
        var account = users.findById(jwt.getSubject())
                .filter(user -> user.isActive() && "doctor".equals(user.getRole())
                        && "DOCTOR".equals(jwt.getClaimAsString("role")) && user.getDoctor() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Chỉ bác sĩ đang hoạt động được tạo ca khám mẫu."));
        var assignedDoctor = account.getDoctor();
        var doctor = doctors.findActiveForBooking(assignedDoctor.getId(),
                assignedDoctor.getBranch().getId(), assignedDoctor.getSpecialty().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Bác sĩ không còn hoạt động tại cơ sở này."));
        LocalDate today = LocalDate.now(ZONE);
        LocalTime now = LocalTime.now(ZONE);
        var times = availability.preview().stream()
                .filter(day -> day.doctorId().equals(doctor.getId()) && day.date().equals(today))
                .flatMap(day -> day.times().stream())
                .sorted(Comparator.naturalOrder())
                .toList();
        if (times.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Hôm nay bác sĩ không còn khung giờ trống để tạo ca khám mẫu.");
        LocalTime time = times.stream().filter(slot ->
                        now.isBefore(LocalTime.of(23, 44)) && slot.isAfter(now.plusMinutes(15)))
                .findFirst().orElse(times.getLast());
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String patientId = "demo-patient-" + suffix;
        String appointmentId = "AT-DEMO-" + suffix;
        String patientName = "Bệnh nhân mẫu " + suffix.substring(0, 4);
        LocalDateTime createdAt = LocalDateTime.now(ZONE);
        try {
            jdbc.update("""
                    insert into user_accounts (id, name, role, active)
                    values (?, ?, 'patient', true)
                    """, patientId, patientName);
            jdbc.update("""
                    insert into appointments (id, booked_by_user_id, branch_id, doctor_id,
                        department_id, specialty_id, booking_mode, appointment_date,
                        appointment_time, status, service_name, quoted_price, duration_minutes,
                        notes, created_at, reviewed_at, reviewed_by, payment_status, prepayment_amount)
                    values (?, ?, ?, ?, ?, ?, 'doctor', ?, ?, 'confirmed',
                        'Ca khám mẫu', 0, 30, 'Dữ liệu minh họa', ?, ?, ?, 'not_due', 0)
                    """, appointmentId, patientId, doctor.getBranch().getId(), doctor.getId(),
                    doctor.getDepartment().getId(), doctor.getSpecialty().getId(), today, time,
                    createdAt, createdAt, account.getId());
            jdbc.update("""
                    insert into appointment_recipients
                        (appointment_id, recipient_type, full_name, phone)
                    values (?, 'self', ?, '0900000000')
                    """, appointmentId, patientName);
            jdbc.update("""
                    insert into medical_records (id, appointment_id, patient_user_id, branch_id,
                        doctor_id, record_date, symptoms, diagnosis, notes, finalized, purchase_choice)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, false, 'undecided')
                    """, "rec-" + appointmentId, appointmentId, patientId,
                    doctor.getBranch().getId(), doctor.getId(), today,
                    "Triệu chứng giả lập để bác sĩ thực hành ghi hồ sơ.",
                    "Chờ bác sĩ khám và cập nhật chẩn đoán.",
                    "Ca demo; không phải thông tin bệnh nhân thật.");
            jdbc.update("""
                    insert into bills (appointment_id, insurance_snapshot, estimate_snapshot,
                        received_at, received_by)
                    values (?, ?, ?, ?, ?)
                    """, appointmentId, "{\"status\":\"none\"}", "{\"total\":0}",
                    createdAt, account.getId());
        } catch (DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Khung giờ mẫu vừa được sử dụng. Vui lòng thử lại.", conflict);
        }
        return appointmentId;
    }
}
