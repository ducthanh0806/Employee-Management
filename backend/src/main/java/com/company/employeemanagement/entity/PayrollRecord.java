package com.company.employeemanagement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
        name = "payroll_record",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_payroll_employee_year_month",
                columnNames = {"employee_id", "pay_year", "pay_month"}))
public class PayrollRecord {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "pay_year", nullable = false)
    private int year;

    @Column(name = "pay_month", nullable = false)
    private int month;

    @Column(name = "base_salary", nullable = false, precision = 15, scale = 0)
    private BigDecimal baseSalary;

    @Column(name = "standard_working_days", nullable = false)
    private int standardWorkingDays;

    @Column(name = "paid_days", nullable = false)
    private int paidDays;

    @Column(name = "worked_days", nullable = false)
    private int workedDays;

    @Column(name = "paid_leave_days", nullable = false)
    private int paidLeaveDays;

    @Column(name = "holiday_days", nullable = false)
    private int holidayDays;

    @Column(name = "unpaid_leave_days", nullable = false)
    private int unpaidLeaveDays;

    @Column(name = "weekend_work_days", nullable = false)
    private int weekendWorkDays;

    @Column(name = "standard_working_minutes", nullable = false)
    private int standardWorkingMinutes;

    @Column(name = "worked_regular_minutes", nullable = false)
    private int workedRegularMinutes;

    @Column(name = "paid_regular_minutes", nullable = false)
    private int paidRegularMinutes;

    @Column(name = "paid_leave_minutes", nullable = false)
    private int paidLeaveMinutes;

    @Column(name = "unpaid_leave_minutes", nullable = false)
    private int unpaidLeaveMinutes;

    @Column(name = "overtime_minutes", nullable = false)
    private int overtimeMinutes;

    @Column(name = "overtime_pay", nullable = false, precision = 15, scale = 0)
    private BigDecimal overtimePay = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 0)
    private BigDecimal allowance = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 0)
    private BigDecimal bonus = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 0)
    private BigDecimal deduction = BigDecimal.ZERO;

    @Column(name = "gross_pay", nullable = false, precision = 15, scale = 0)
    private BigDecimal grossPay = BigDecimal.ZERO;

    @Column(name = "net_pay", nullable = false, precision = 15, scale = 0)
    private BigDecimal netPay = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayrollStatus status = PayrollStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finalized_by")
    private Employee finalizedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finalized_by_user_id")
    private AppUser finalizedByUser;

    @Column(name = "finalized_at")
    private LocalDateTime finalizedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now(DEFAULT_ZONE);
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
        if (this.status == null) {
            this.status = PayrollStatus.DRAFT;
        }
        if (this.allowance == null) {
            this.allowance = BigDecimal.ZERO;
        }
        if (this.bonus == null) {
            this.bonus = BigDecimal.ZERO;
        }
        if (this.deduction == null) {
            this.deduction = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now(DEFAULT_ZONE);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee employee) {
        this.employee = employee;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public int getMonth() {
        return month;
    }

    public void setMonth(int month) {
        this.month = month;
    }

    public BigDecimal getBaseSalary() {
        return baseSalary;
    }

    public void setBaseSalary(BigDecimal baseSalary) {
        this.baseSalary = baseSalary;
    }

    public int getStandardWorkingDays() {
        return standardWorkingDays;
    }

    public void setStandardWorkingDays(int standardWorkingDays) {
        this.standardWorkingDays = standardWorkingDays;
    }

    public int getPaidDays() {
        return paidDays;
    }

    public void setPaidDays(int paidDays) {
        this.paidDays = paidDays;
    }

    public int getWorkedDays() {
        return workedDays;
    }

    public void setWorkedDays(int workedDays) {
        this.workedDays = workedDays;
    }

    public int getPaidLeaveDays() {
        return paidLeaveDays;
    }

    public void setPaidLeaveDays(int paidLeaveDays) {
        this.paidLeaveDays = paidLeaveDays;
    }

    public int getHolidayDays() {
        return holidayDays;
    }

    public void setHolidayDays(int holidayDays) {
        this.holidayDays = holidayDays;
    }

    public int getUnpaidLeaveDays() {
        return unpaidLeaveDays;
    }

    public void setUnpaidLeaveDays(int unpaidLeaveDays) {
        this.unpaidLeaveDays = unpaidLeaveDays;
    }

    public int getWeekendWorkDays() {
        return weekendWorkDays;
    }

    public void setWeekendWorkDays(int weekendWorkDays) {
        this.weekendWorkDays = weekendWorkDays;
    }

    public int getStandardWorkingMinutes() {
        return standardWorkingMinutes;
    }

    public void setStandardWorkingMinutes(int standardWorkingMinutes) {
        this.standardWorkingMinutes = standardWorkingMinutes;
    }

    public int getWorkedRegularMinutes() {
        return workedRegularMinutes;
    }

    public void setWorkedRegularMinutes(int workedRegularMinutes) {
        this.workedRegularMinutes = workedRegularMinutes;
    }

    public int getPaidRegularMinutes() {
        return paidRegularMinutes;
    }

    public void setPaidRegularMinutes(int paidRegularMinutes) {
        this.paidRegularMinutes = paidRegularMinutes;
    }

    public int getPaidLeaveMinutes() {
        return paidLeaveMinutes;
    }

    public void setPaidLeaveMinutes(int paidLeaveMinutes) {
        this.paidLeaveMinutes = paidLeaveMinutes;
    }

    public int getUnpaidLeaveMinutes() {
        return unpaidLeaveMinutes;
    }

    public void setUnpaidLeaveMinutes(int unpaidLeaveMinutes) {
        this.unpaidLeaveMinutes = unpaidLeaveMinutes;
    }

    public int getOvertimeMinutes() {
        return overtimeMinutes;
    }

    public void setOvertimeMinutes(int overtimeMinutes) {
        this.overtimeMinutes = overtimeMinutes;
    }

    public BigDecimal getOvertimePay() {
        return overtimePay;
    }

    public void setOvertimePay(BigDecimal overtimePay) {
        this.overtimePay = overtimePay;
    }

    public BigDecimal getAllowance() {
        return allowance;
    }

    public void setAllowance(BigDecimal allowance) {
        this.allowance = allowance;
    }

    public BigDecimal getBonus() {
        return bonus;
    }

    public void setBonus(BigDecimal bonus) {
        this.bonus = bonus;
    }

    public BigDecimal getDeduction() {
        return deduction;
    }

    public void setDeduction(BigDecimal deduction) {
        this.deduction = deduction;
    }

    public BigDecimal getGrossPay() {
        return grossPay;
    }

    public void setGrossPay(BigDecimal grossPay) {
        this.grossPay = grossPay;
    }

    public BigDecimal getNetPay() {
        return netPay;
    }

    public void setNetPay(BigDecimal netPay) {
        this.netPay = netPay;
    }

    public PayrollStatus getStatus() {
        return status;
    }

    public void setStatus(PayrollStatus status) {
        this.status = status;
    }

    public Employee getFinalizedBy() {
        return finalizedBy;
    }

    public void setFinalizedBy(Employee finalizedBy) {
        this.finalizedBy = finalizedBy;
    }

    public AppUser getFinalizedByUser() {
        return finalizedByUser;
    }

    public void setFinalizedByUser(AppUser finalizedByUser) {
        this.finalizedByUser = finalizedByUser;
    }

    public LocalDateTime getFinalizedAt() {
        return finalizedAt;
    }

    public void setFinalizedAt(LocalDateTime finalizedAt) {
        this.finalizedAt = finalizedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
