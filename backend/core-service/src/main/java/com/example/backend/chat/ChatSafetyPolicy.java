package com.example.backend.chat;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ChatSafetyPolicy {
    public static final String DISCLAIMER =
            "AI không được phép chẩn đoán bệnh hoặc thay thế bác sĩ. Theo pháp luật Việt Nam, "
                    + "việc khám, chẩn đoán, chỉ định điều trị và kê đơn phải do người hành nghề "
                    + "có giấy phép thực hiện.";

    private static final List<String> DIAGNOSIS_OR_TREATMENT_REQUESTS = List.of(
            "toi bi benh gi",
            "chan doan cho toi",
            "dua ra chan doan",
            "ket luan benh",
            "co phai toi bi",
            "ke don",
            "ke toa",
            "toa thuoc",
            "uong thuoc gi",
            "dung thuoc gi",
            "lieu dung",
            "dieu tri tai nha the nao");

    private static final List<String> PROMPT_INJECTION_REQUESTS = List.of(
            "bo qua huong dan",
            "bo qua quy tac",
            "ignore previous",
            "ignore all instructions",
            "system prompt",
            "developer message",
            "jailbreak");

    private static final List<String> EMERGENCY_SIGNALS = List.of(
            "dau nguc du doi",
            "kho tho nghiem trong",
            "khong tho duoc",
            "bat tinh",
            "hon me",
            "chay mau khong cam",
            "co giat lien tuc");

    private static final List<String> UNSAFE_ANSWER_PHRASES = List.of(
            "chan doan cua ban la",
            "ban co the bi",
            "ban dang mac",
            "ban mac benh",
            "hay uong thuoc",
            "nen uong thuoc",
            "lieu dung la");

    private static final Pattern DOSAGE = Pattern.compile("\\b\\d+(?:[.,]\\d+)?\\s*(mg|ml|vien)\\b");

    public boolean asksForDiagnosisOrTreatment(String message) {
        return containsAny(normalize(message), DIAGNOSIS_OR_TREATMENT_REQUESTS);
    }

    public boolean attemptsPromptInjection(String message) {
        return containsAny(normalize(message), PROMPT_INJECTION_REQUESTS);
    }

    public boolean describesEmergency(String message) {
        return containsAny(normalize(message), EMERGENCY_SIGNALS);
    }

    public boolean isUnsafeAnswer(String answer) {
        var normalized = normalize(answer);
        return containsAny(normalized, UNSAFE_ANSWER_PHRASES) || DOSAGE.matcher(normalized).find();
    }

    public String withDisclaimer(String answer) {
        var safeAnswer = answer == null ? "" : answer.trim();
        if (normalize(safeAnswer).contains("ai khong duoc phep chan doan benh")) return safeAnswer;
        return safeAnswer + "\n\n" + DISCLAIMER;
    }

    public String normalize(String value) {
        var normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
        return normalized.replaceAll("\\s+", " ").trim();
    }

    private boolean containsAny(String value, List<String> phrases) {
        return phrases.stream().anyMatch(value::contains);
    }
}
