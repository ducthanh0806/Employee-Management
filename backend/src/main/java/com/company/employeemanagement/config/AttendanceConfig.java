package com.company.employeemanagement.config;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AttendanceConfig.AttendanceProperties.class)
public class AttendanceConfig {

    @Bean
    public Clock systemClock(AttendanceProperties properties) {
        return Clock.system(properties.zoneId());
    }

    @ConfigurationProperties(prefix = "app.attendance")
    public static class AttendanceProperties {

        private String timezone = "Asia/Ho_Chi_Minh";
        private LocalTime workStart = LocalTime.of(8, 30);
        private LocalTime workEnd = LocalTime.of(17, 30);
        private int graceMinutes = 15;
        private LocalTime lunchStart = LocalTime.of(12, 0);
        private LocalTime lunchEnd = LocalTime.of(13, 0);
        private int standardMinutesPerDay = 480;
        private BigDecimal overtimeWeekdayRate = new BigDecimal("1.5");
        private BigDecimal overtimeWeekendRate = new BigDecimal("2.0");
        private BigDecimal overtimeHolidayRate = new BigDecimal("3.0");

        public String getTimezone() {
            return timezone;
        }

        public void setTimezone(String timezone) {
            this.timezone = timezone;
        }

        public LocalTime getWorkStart() {
            return workStart;
        }

        public void setWorkStart(LocalTime workStart) {
            this.workStart = workStart;
        }

        public LocalTime getWorkEnd() {
            return workEnd;
        }

        public void setWorkEnd(LocalTime workEnd) {
            this.workEnd = workEnd;
        }

        public int getGraceMinutes() {
            return graceMinutes;
        }

        public void setGraceMinutes(int graceMinutes) {
            this.graceMinutes = graceMinutes;
        }

        public LocalTime getLunchStart() {
            return lunchStart;
        }

        public void setLunchStart(LocalTime lunchStart) {
            this.lunchStart = lunchStart;
        }

        public LocalTime getLunchEnd() {
            return lunchEnd;
        }

        public void setLunchEnd(LocalTime lunchEnd) {
            this.lunchEnd = lunchEnd;
        }

        public int getStandardMinutesPerDay() {
            return standardMinutesPerDay;
        }

        public void setStandardMinutesPerDay(int standardMinutesPerDay) {
            this.standardMinutesPerDay = standardMinutesPerDay;
        }

        public BigDecimal getOvertimeWeekdayRate() {
            return overtimeWeekdayRate;
        }

        public void setOvertimeWeekdayRate(BigDecimal overtimeWeekdayRate) {
            this.overtimeWeekdayRate = overtimeWeekdayRate;
        }

        public BigDecimal getOvertimeWeekendRate() {
            return overtimeWeekendRate;
        }

        public void setOvertimeWeekendRate(BigDecimal overtimeWeekendRate) {
            this.overtimeWeekendRate = overtimeWeekendRate;
        }

        public BigDecimal getOvertimeHolidayRate() {
            return overtimeHolidayRate;
        }

        public void setOvertimeHolidayRate(BigDecimal overtimeHolidayRate) {
            this.overtimeHolidayRate = overtimeHolidayRate;
        }

        public ZoneId zoneId() {
            return ZoneId.of(timezone);
        }

        public LocalTime lateThreshold() {
            return workStart.plusMinutes(graceMinutes);
        }

        public LocalTime earlyLeaveThreshold() {
            return workEnd.minusMinutes(graceMinutes);
        }
    }
}
