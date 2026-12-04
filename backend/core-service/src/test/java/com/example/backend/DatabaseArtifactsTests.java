package com.example.backend;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseArtifactsTests {
    @Test
    void bootstrapContainsAllServiceSchemasAndMockRows() throws Exception {
        var bootstrap = Files.readString(
                Path.of("../database/antam_mysql.sql"),
                StandardCharsets.UTF_8);

        assertThat(bootstrap).contains(
                "CREATE DATABASE IF NOT EXISTS antam_core",
                "CREATE DATABASE IF NOT EXISTS antam_auth",
                "CREATE DATABASE IF NOT EXISTS antam_notification",
                "create table doctor_availability_rules",
                "create table doctor_schedule_exceptions",
                "insert into doctor_availability_rules",
                "create table payment_attempts",
                "CREATE TABLE IF NOT EXISTS notification_outbox",
                "CREATE TABLE IF NOT EXISTS auth_users",
                "ALTER TABLE user_accounts DROP COLUMN password_hash",
                "WHEN 'superAdmin' THEN 'SUPER_ADMIN'",
                "CREATE TABLE IF NOT EXISTS email_deliveries");
        assertThat(bootstrap).doesNotContain(
                "phone, password_hash, branch_id",
                "doctor_schedules",
                "schedule_slots");
        var coreSchema = bootstrap.substring(
                bootstrap.indexOf("USE antam_core;"),
                bootstrap.indexOf("-- Authentication service schema."));
        assertThat(coreSchema).contains("CREATE TABLE IF NOT EXISTS antam_core.notification_outbox");
    }
}
