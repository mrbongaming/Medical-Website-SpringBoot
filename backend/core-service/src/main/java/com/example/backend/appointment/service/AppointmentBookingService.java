package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.CreateAppointmentRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.entity.AppointmentRecipient;
import com.example.backend.appointment.repository.AppointmentRecipientRepository;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.repository.BranchRepository;
import com.example.backend.department.repository.DepartmentRepository;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.exampackage.entity.ExamPackage;
import com.example.backend.exampackage.repository.ExamPackageRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.specialty.entity.Specialty;
import com.example.backend.specialty.repository.SpecialtyRepository;
import com.example.backend.user.ProfileController;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AppointmentBookingService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final DoctorAvailabilityService availability;
    private final ProfileController profiles;
    private final UserAccountRepository users;
    private final FacilityAvailabilityService facilities;
    private final BranchRepository branches;
    private final DepartmentRepository departments;
    private final SpecialtyRepository specialties;
    private final ExamPackageRepository packages;
    private final DoctorRepository doctors;
    private final AppointmentRepository appointments;
    private final AppointmentRecipientRepository recipients;

    public AppointmentBookingService(
            DoctorAvailabilityService availability,
            ProfileController profiles,
            UserAccountRepository users,
            FacilityAvailabilityService facilities,
            BranchRepository branches,
            DepartmentRepository departments,
            SpecialtyRepository specialties,
            ExamPackageRepository packages,
            DoctorRepository doctors,
            AppointmentRepository appointments,
            AppointmentRecipientRepository recipients) {
        this.availability = availability;
        this.profiles = profiles;
        this.users = users;
        this.facilities = facilities;
        this.branches = branches;
        this.departments = departments;
        this.specialties = specialties;
        this.packages = packages;
        this.doctors = doctors;
        this.appointments = appointments;
        this.recipients = recipients;
    }

    @Transactional
    public String book(CreateAppointmentRequest request, Jwt jwt) {
        String role = jwt.getClaimAsString("role");
        boolean staffBooking = "STAFF".equals(role);
        if (!staffBooking && !"PATIENT".equals(role)) bad("Không có quyền đặt lịch.");
        String patientId = jwt.getSubject();
        if (staffBooking) {
            var staff = users.findById(jwt.getSubject())
                    .filter(user -> user.isActive() && "staff".equals(user.getRole()) && user.getBranch() != null)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Nhân viên chưa được gán cơ sở."));
            if (!staff.getBranch().getId().equals(request.branchId()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ được đặt lịch tại cơ sở của mình.");
            var account = users.findById(request.patientId() == null ? "" : request.patientId())
                    .filter(user -> user.isActive() && "patient".equals(user.getRole()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy tài khoản bệnh nhân."));
            if (!request.phone().equals(account.getPhone())) bad("Số điện thoại không khớp tài khoản bệnh nhân.");
            if (!"self".equals(request.recipientType()) || !request.patientName().equals(account.getName()))
                bad("Thông tin người khám không khớp tài khoản bệnh nhân.");
            patientId = account.getId();
        } else if (request.patientId() != null && !request.patientId().isBlank()) {
            bad("Bệnh nhân không thể đặt thay tài khoản khác.");
        }
        var today = LocalDate.now(ZONE);
        if (!request.date().isAfter(today) || request.date().isAfter(today.plusDays(119)))
            bad("Ngày khám phải nằm trong 119 ngày tới.");
        if (!request.phone().matches("0[0-9]{9}")) bad("Số điện thoại không hợp lệ.");
        if (request.patientName().isBlank()) bad("Cần nhập tên người khám.");
        var relative = "relative".equals(request.recipientType());
        if (!relative && !"self".equals(request.recipientType())) bad("Người khám không hợp lệ.");
        if (relative && (request.relationship() == null || request.relationship().isBlank()
                || request.patientBirthDate() == null || request.patientAddress() == null
                || request.patientAddress().isBlank())) bad("Thiếu thông tin người thân.");
        if (request.patientBirthDate() != null && request.patientBirthDate().isAfter(today))
            bad("Ngày sinh không hợp lệ.");

        var branch = branches.findByIdAndActiveTrue(request.branchId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Cơ sở không còn hoạt động."));
        var department = departments
                .findFirstByBranch_IdAndSpecialty_IdAndActiveTrue(request.branchId(), request.specialtyId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Chuyên khoa không có tại cơ sở này."));
        var specialty = specialties.findByIdAndActiveTrue(request.specialtyId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Chuyên khoa không còn hoạt động."));

        String mode;
        BigDecimal price;
        String serviceName;
        ExamPackage examPackage = null;
        Doctor doctor = null;
        String doctorId = request.doctorId() == null || request.doctorId().isBlank() ? null : request.doctorId();
        String packageId = request.packageId() == null || request.packageId().isBlank() ? null : request.packageId();
        if (packageId != null) {
            examPackage = packages
                    .findByIdAndActiveTrueAndSpecialty_IdAndBranches_Id(
                            packageId, request.specialtyId(), request.branchId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Gói khám không có tại cơ sở này."));
            serviceName = examPackage.getName();
            price = examPackage.getPrice();
        } else {
            serviceName = specialty.getName();
            price = null;
        }
        if (doctorId != null) {
            // Lock the doctor row so concurrent requests for the same slot are serialized.
            doctor = doctors.findActiveForBooking(doctorId, request.branchId(), request.specialtyId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Bác sĩ không có tại cơ sở này."));
            if (request.time() == null) bad("Cần chọn giờ khám.");
            var available = availability.preview().stream().anyMatch(day ->
                    day.doctorId().equals(doctorId) && day.date().equals(request.date())
                            && day.times().contains(request.time()));
            if (!available) bad("Khung giờ đã được đặt hoặc không còn khả dụng.");
            mode = "doctor";
            if (price == null) price = doctor.getPrice();
        } else {
            if (packageId == null) bad("Vui lòng chọn bác sĩ hoặc gói khám.");
            if (facilities.availableTimes(request.branchId(), request.date(), patientId, "").isEmpty())
                bad("Ngày này không còn giờ tiếp nhận tại cơ sở. Vui lòng chọn ngày khác.");
            mode = "facility";
        }
        if (price == null || price.signum() <= 0) bad("Giá dịch vụ không hợp lệ.");
        if (!staffBooking) profiles.ensureAccount(jwt);
        var patient = users.findById(patientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Không tìm thấy tài khoản bệnh nhân."));
        if (!staffBooking && !relative) {
            patient.fillMissingProfile(request.phone(), request.patientBirthDate(), request.patientAddress());
            users.save(patient);
        }
        var id = "AT-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        try {
            appointments.saveAndFlush(Appointment.booking(
                    id,
                    patient,
                    branch,
                    doctor,
                    department,
                    specialty,
                    examPackage,
                    mode,
                    request.date(),
                    request.time(),
                    serviceName,
                    price,
                    request.notes(),
                    OffsetDateTime.now(ZoneOffset.UTC)));
        } catch (DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Khung giờ vừa được đặt. Vui lòng chọn giờ khác.");
        }
        recipients.save(AppointmentRecipient.booking(
                id,
                request.recipientType(),
                request.relationship(),
                request.patientName(),
                request.phone(),
                request.patientBirthDate(),
                request.patientAddress()));
        return id;
    }

    private static void bad(String message) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
