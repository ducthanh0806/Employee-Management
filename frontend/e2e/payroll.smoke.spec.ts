import { expect, test, type Page } from '@playwright/test';

function getCurrentVnYearMonth() {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(new Date());
  return {
    year: Number(parts.find((p) => p.type === 'year')?.value ?? '2026'),
    month: Number(parts.find((p) => p.type === 'month')?.value ?? '12'),
  };
}

async function setupPayrollMock(page: Page) {
  await page.addInitScript(() => {
    window.localStorage.setItem('ems_auth_token', 'e2e-mock-token');
    window.localStorage.setItem('app_language', 'vi');
    window.localStorage.removeItem('app_sidebar_collapsed');
  });

  const { year, month } = getCurrentVnYearMonth();
  const rows = Array.from({ length: 12 }, (_, i) => ({
    id: i + 1,
    employeeId: i + 2,
    employeeCode: `EMP${String(i + 2).padStart(3, '0')}`,
    employeeName: `Nhân viên Lương ${String(i + 1).padStart(2, '0')}`,
    departmentId: i % 2 === 0 ? 1 : 2,
    departmentName: i % 2 === 0 ? 'Công nghệ thông tin' : 'Nhân sự',
    positionName: i % 2 === 0 ? 'Lập trình viên' : 'Chuyên viên Nhân sự',
    employeeStatus: 'ACTIVE',
    year,
    month,
    baseSalary: 18000000,
    standardWorkingDays: 22,
    paidDays: 21,
    workedDays: 20,
    paidLeaveDays: 1,
    holidayDays: 0,
    unpaidLeaveDays: 0,
    weekendWorkDays: 0,
    standardWorkingMinutes: 10560,
    workedRegularMinutes: 9600,
    paidRegularMinutes: 10080,
    paidLeaveMinutes: 480,
    unpaidLeaveMinutes: 0,
    overtimeMinutes: 120,
    overtimePay: 500000,
    // Row 0: all zero; Row 1: allowance only; Row 2: allowance + bonus; others: mixed
    allowance: i === 0 ? 0 : i % 2 === 1 ? 1000000 : 500000,
    bonus: i === 0 || i === 1 ? 0 : 300000,
    deduction: i >= 3 && i % 3 === 0 ? 100000 : 0,
    grossPay: 17500000,
    netPay: 19000000,
    status: 'DRAFT',
    finalizedById: null,
    finalizedByName: null,
    finalizedAt: null,
    createdAt: `${year}-${String(month).padStart(2, '0')}-01T08:00:00`,
    updatedAt: `${year}-${String(month).padStart(2, '0')}-01T08:00:00`,
  }));

  await page.route(
    (url) => url.pathname.startsWith('/api/'),
    async (route) => {
      const url = new URL(route.request().url());
      const pathname = url.pathname.replace(/^\/api/, '');

      if (pathname === '/auth/me') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            userId: 1,
            username: 'ADMIN001',
            fullName: 'Nguyễn Quản Trị',
            role: 'ADMIN',
            employeeId: 1,
            employeeCode: 'ADMIN001',
            departmentId: 1,
            departmentName: 'Công nghệ thông tin',
            avatar: null,
            mustChangePassword: false,
          }),
        });
      }

      if (pathname === '/payroll') {
        const pageNum = Number(url.searchParams.get('page') ?? '0');
        const size = Number(url.searchParams.get('size') ?? '10');
        const start = pageNum * size;
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            content: rows.slice(start, start + size),
            totalElements: rows.length,
            totalPages: Math.ceil(rows.length / size),
            number: pageNum,
            size,
          }),
        });
      }

      if (pathname === '/departments' || pathname === '/positions') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify([
            { id: 1, code: 'IT', name: 'Công nghệ thông tin', employeeCount: 10 },
            { id: 2, code: 'HR', name: 'Nhân sự', employeeCount: 5 },
          ]),
        });
      }

      if (pathname === '/notifications') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({ unreadCount: 0, items: [] }),
        });
      }

      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 1,
        }),
      });
    },
  );
}

test.describe('Payroll Management Smoke Tests', () => {
  test('1440x900 & 1280x720 (light & dark): no body scroll, compact header/rows, tall table, zero-allowance dash', async ({
    page,
  }) => {
    await setupPayrollMock(page);
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/payroll-management');

    await expect(page.locator('h1')).toContainText('Quản lý Bảng lương');
    await expect(page.locator('tbody tr')).toHaveCount(11); // 10 rows + summary row

    // Row 0 has allowance=0, bonus=0, deduction=0 -> renders "—" in Phụ cấp column (5th cell)
    const firstRowAllowanceCell = page.locator('tbody tr').first().locator('td').nth(4);
    await expect(firstRowAllowanceCell).toHaveText('—');

    for (const vp of [
      { width: 1440, height: 900, minScrollH: 450 },
      { width: 1280, height: 720, minScrollH: 320 },
    ]) {
      await page.setViewportSize({ width: vp.width, height: vp.height });

      for (const theme of ['light', 'dark'] as const) {
        await page.evaluate((mode) => {
          document.documentElement.setAttribute('data-theme', mode);
        }, theme);

        const metrics = await page.evaluate(() => {
          const cards = Array.from(document.querySelectorAll('.summary-strip-card'));
          const cardHeights = cards.map((c) => Math.round(c.getBoundingClientRect().height));
          const cardWidths = cards.map((c) => Math.round(c.getBoundingClientRect().width));
          const callout = document.querySelector('.callout-warning-slim');
          const scrollEl = document.querySelector('.data-table-scroll')!;
          const firstRow = document.querySelector('tbody tr')!;
          const actionBtn = firstRow.querySelector('.row-action-btn')!;
          return {
            docScrollHeight: document.documentElement.scrollHeight,
            viewportHeight: window.innerHeight,
            cardHeights,
            cardWidths,
            calloutHeight: callout ? Math.round(callout.getBoundingClientRect().height) : 0,
            tableScrollHeight: Math.round(scrollEl.getBoundingClientRect().height),
            firstRowHeight: Math.round(firstRow.getBoundingClientRect().height),
            actionBtnWidth: Math.round(actionBtn.getBoundingClientRect().width),
            actionBtnHeight: Math.round(actionBtn.getBoundingClientRect().height),
          };
        });

        expect(metrics.docScrollHeight).toBeLessThanOrEqual(metrics.viewportHeight + 1);
        expect(metrics.tableScrollHeight).toBeGreaterThanOrEqual(vp.minScrollH);
        expect(metrics.firstRowHeight).toBeLessThanOrEqual(58);
        expect(metrics.actionBtnWidth).toBeGreaterThanOrEqual(32);
        expect(metrics.actionBtnHeight).toBeGreaterThanOrEqual(32);
        for (const h of metrics.cardHeights) {
          expect(h).toBeLessThanOrEqual(66);
        }
        expect(Math.max(...metrics.cardWidths) - Math.min(...metrics.cardWidths)).toBeLessThanOrEqual(2);
        expect(metrics.calloutHeight).toBeGreaterThan(0);
        expect(metrics.calloutHeight).toBeLessThanOrEqual(40);
      }
    }
  });

  test('month-not-ended callout can be dismissed and stays hidden across reload for the same month', async ({
    page,
  }) => {
    await setupPayrollMock(page);
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/payroll-management');

    const callout = page.locator('.callout-warning-slim[role="status"]');
    await expect(callout).toBeVisible();

    const closeBtn = callout.getByRole('button', { name: 'Đóng' });
    await closeBtn.click();
    await expect(callout).toHaveCount(0);

    // Reloading the same month in the same session keeps the callout dismissed
    await page.reload();
    await expect(page.locator('tbody tr').first()).toBeVisible();
    await expect(callout).toHaveCount(0);

    // Verify sessionStorage stores dismissal scoped to the current month only
    const { year, month } = getCurrentVnYearMonth();
    const currentKey = `payroll_month_notice_dismissed_${year}-${String(month).padStart(2, '0')}`;
    const storedValue = await page.evaluate((key) => window.sessionStorage.getItem(key), currentKey);
    expect(storedValue).toBe('1');
  });
});
