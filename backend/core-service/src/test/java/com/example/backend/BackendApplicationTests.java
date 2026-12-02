package com.example.backend;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.appointment.repository.AppointmentRecipientRepository;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.branch.repository.BranchRepository;
import com.example.backend.department.repository.DepartmentRepository;
import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.exampackage.repository.ExamPackageRepository;
import com.example.backend.medicine.repository.MedicineRepository;
import com.example.backend.payment.PaymentAttempt;
import com.example.backend.payment.PaymentAttemptRepository;
import com.example.backend.payment.PaymentRepository;
import com.example.backend.schedule.DoctorAvailabilityRuleRepository;
import com.example.backend.schedule.DoctorScheduleExceptionRepository;
import com.example.backend.specialty.repository.SpecialtyRepository;
import com.example.backend.user.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.data.jpa.repositories.enabled=false",
            "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration"
        })
class BackendApplicationTests {
    @LocalServerPort private int port;

    @MockitoBean BranchRepository branchRepository;
    @MockitoBean DepartmentRepository departmentRepository;
    @MockitoBean SpecialtyRepository specialtyRepository;
    @MockitoBean DoctorRepository doctorRepository;
    @MockitoBean ExamPackageRepository examPackageRepository;
    @MockitoBean AppointmentRepository appointmentRepository;
    @MockitoBean AppointmentRecipientRepository appointmentRecipientRepository;
    @MockitoBean MedicineRepository medicineRepository;
    @MockitoBean PaymentAttemptRepository paymentAttemptRepository;
    @MockitoBean PaymentRepository paymentRepository;
    @MockitoBean UserAccountRepository userAccountRepository;
    @MockitoBean DoctorAvailabilityRuleRepository doctorAvailabilityRuleRepository;
    @MockitoBean DoctorScheduleExceptionRepository doctorScheduleExceptionRepository;
    @MockitoBean JdbcTemplate jdbcTemplate;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void publicBranchEndpointIsAvailable() throws Exception {
        var response = get("/api/public/branches");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("[]");
    }

    @Test
    void publicDepartmentEndpointIsAvailable() throws Exception {
        var response = get("/api/public/departments");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("[]");
    }

    @Test
    void publicScheduleEndpointComputesAnEmptyPreviewWithoutRules() throws Exception {
        var response = get("/api/public/schedules");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("[]");
    }

    @Test
    void publicVnpayStatusReturnsTheAttemptState() throws Exception {
        var txnRef = "1234567890abcdef1234567890abcdef";
        var attempt = PaymentAttempt.pending(
                txnRef, null, new BigDecimal("1000"), "", OffsetDateTime.now().plusMinutes(15));
        attempt.markPaid("sandbox-transaction");
        when(paymentAttemptRepository.findByIdWithAppointment(txnRef)).thenReturn(Optional.of(attempt));

        var response = get("/api/public/payments/vnpay/status?txnRef=" + txnRef);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"paid\"");
    }

    @Test
    void publicVnpayStatusIncludesLatePaymentRefundState() throws Exception {
        var txnRef = "abcdef1234567890abcdef1234567890";
        var appointment = mock(Appointment.class);
        when(appointment.getPaymentStatus()).thenReturn("refund_pending");
        var attempt = PaymentAttempt.pending(
                txnRef, appointment, new BigDecimal("1000"), "", OffsetDateTime.now().plusMinutes(15));
        attempt.markPaid("sandbox-transaction");
        when(paymentAttemptRepository.findByIdWithAppointment(txnRef)).thenReturn(Optional.of(attempt));

        var response = get("/api/public/payments/vnpay/status?txnRef=" + txnRef);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"refund_pending\"");
    }

    @Test
    void publicVnpayStatusReturnsNotFoundForUnknownAttempt() throws Exception {
        var response = get("/api/public/payments/vnpay/status?txnRef=unknown");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"code\":\"payment_attempt_not_found\"");
    }

    @Test
    void appointmentEndpointRequiresAuthentication() throws Exception {
        var response = get("/api/appointments");

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void bookingEndpointRequiresAuthentication() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/appointments"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void chatEndpointRequiresAuthentication() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/chat"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"Tôi nên khám ở đâu?\"}"))
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

}
