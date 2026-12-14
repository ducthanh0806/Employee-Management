import { expect, test, type Page } from '@playwright/test';

async function setupDashboardMock(page: Page) {
  await page.addInitScript(() => {
    window.localStorage.setItem('ems_auth_token', 'e2e-mock-token');
    window.localStorage.setItem('app_language', 'vi');
    window.localStorage.removeItem('app_sidebar_collapsed');
  });

  await page.route(
    (url) => url.pathname.startsWith('/api/'),
    async (route) => {
      const pathname = new URL(route.request().url()).pathname.replace(/^\/api/, '');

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

      if (pathname === '/dashboard') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            year: 2026,
            month: 12,
            totalActive: 48,
            totalResigned: 6,
            newHires: 4,
            resignedInPeriod: 1,
            resignedWithoutDateCount: 0,
            byDepartment: [
              {
                departmentId: 1,
                departmentCode: 'IT',
                departmentName: 'Công nghệ thông tin',
                activeCount: 18,
                percent: 37.5,
              },
              {
                departmentId: 2,
                departmentCode: 'HR',
                departmentName: 'Nhân sự',
                activeCount: 8,
                percent: 16.7,
              },
              {
                departmentId: 3,
                departmentCode: 'FIN',
                departmentName: 'Tài chính - Kế toán',
                activeCount: 10,
                percent: 20.8,
              },
              {
                departmentId: 4,
                departmentCode: 'MKT',
                departmentName: 'Marketing',
                activeCount: 12,
                percent: 25.0,
              },
            ],
          }),
        });
      }

      if (pathname === '/departments' || pathname === '/positions') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: '[]',
        });
      }

      if (pathname === '/notifications') {
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({ unreadCount: 0, items: [] }),
        });
      }

      if (pathname === '/leave' || pathname === '/password-reset-requests') {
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
      }

      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({}),
      });
    },
  );
}

test.describe('Dashboard Smoke Tests', () => {
  test('1440x900: fits without vertical scroll, title unclipped, chart bars have no hover highlight in light & dark mode', async ({
    page,
  }) => {
    await setupDashboardMock(page);
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/dashboard');

    await expect(page.locator('h1')).toContainText('Dashboard Nhân sự');
    await expect(page.locator('.dash-chart-card')).toBeVisible();

    const layoutCheck = await page.evaluate(() => {
      const topbar = document.querySelector('.app-topbar')!.getBoundingClientRect();
      const h1 = document.querySelector('.dash-header h1')!.getBoundingClientRect();
      const appContent = document.querySelector('.app-content')!;
      return {
        htmlScrollHeight: document.documentElement.scrollHeight,
        bodyScrollHeight: document.body.scrollHeight,
        viewportHeight: window.innerHeight,
        appContentScrollHeight: appContent.scrollHeight,
        appContentClientHeight: appContent.clientHeight,
        topbarBottom: topbar.bottom,
        h1Top: h1.top,
      };
    });

    expect(layoutCheck.htmlScrollHeight).toBeLessThanOrEqual(layoutCheck.viewportHeight + 1);
    expect(layoutCheck.bodyScrollHeight).toBeLessThanOrEqual(layoutCheck.viewportHeight + 1);
    expect(layoutCheck.appContentScrollHeight).toBeLessThanOrEqual(
      layoutCheck.appContentClientHeight + 1,
    );
    expect(layoutCheck.h1Top).toBeGreaterThanOrEqual(layoutCheck.topbarBottom);

    for (const theme of ['light', 'dark'] as const) {
      await page.evaluate((mode) => {
        document.documentElement.setAttribute('data-theme', mode);
      }, theme);

      const firstCol = page.locator('.dept-chart-col').first();
      const firstBar = firstCol.locator('.dept-chart-bar');
      const secondBar = page.locator('.dept-chart-col').nth(1).locator('.dept-chart-bar');

      const beforeHover = await page.evaluate(() => {
        const bars = document.querySelectorAll('.dept-chart-bar');
        const col = document.querySelector('.dept-chart-col')!;
        const s1 = getComputedStyle(bars[0]);
        const s2 = getComputedStyle(bars[1]);
        return {
          colCursor: getComputedStyle(col).cursor,
          barCursor: s1.cursor,
          bar1Bg: s1.backgroundColor,
          bar1Opacity: s1.opacity,
          bar2Bg: s2.backgroundColor,
          bar2Opacity: s2.opacity,
        };
      });

      expect(beforeHover.colCursor).not.toBe('pointer');
      expect(beforeHover.barCursor).not.toBe('pointer');

      await firstCol.hover();

      const afterHover = await page.evaluate(() => {
        const bars = document.querySelectorAll('.dept-chart-bar');
        const s1 = getComputedStyle(bars[0]);
        const s2 = getComputedStyle(bars[1]);
        return {
          bar1Bg: s1.backgroundColor,
          bar1Opacity: s1.opacity,
          bar2Bg: s2.backgroundColor,
          bar2Opacity: s2.opacity,
        };
      });

      expect(afterHover.bar1Bg).toBe(beforeHover.bar1Bg);
      expect(afterHover.bar1Opacity).toBe(beforeHover.bar1Opacity);
      expect(afterHover.bar2Bg).toBe(beforeHover.bar2Bg);
      expect(afterHover.bar2Opacity).toBe(beforeHover.bar2Opacity);
      await expect(firstBar).toBeVisible();
      await expect(secondBar).toBeVisible();
    }
  });

  test('1280x720: scrolls inside .app-content without outer scroll and keeps title unclipped at top', async ({
    page,
  }) => {
    await setupDashboardMock(page);
    await page.setViewportSize({ width: 1280, height: 720 });
    await page.goto('/dashboard');

    await expect(page.locator('h1')).toContainText('Dashboard Nhân sự');
    await expect(page.locator('.dash-chart-card')).toBeVisible();

    const check = await page.evaluate(() => {
      const topbar = document.querySelector('.app-topbar')!.getBoundingClientRect();
      const h1 = document.querySelector('.dash-header h1')!.getBoundingClientRect();
      const appContent = document.querySelector('.app-content')!;
      return {
        htmlScrollHeight: document.documentElement.scrollHeight,
        bodyScrollHeight: document.body.scrollHeight,
        viewportHeight: window.innerHeight,
        appContentScrollHeight: appContent.scrollHeight,
        appContentClientHeight: appContent.clientHeight,
        appContentScrollTop: appContent.scrollTop,
        topbarBottom: topbar.bottom,
        h1Top: h1.top,
      };
    });

    expect(check.htmlScrollHeight).toBeLessThanOrEqual(check.viewportHeight + 1);
    expect(check.bodyScrollHeight).toBeLessThanOrEqual(check.viewportHeight + 1);
    expect(check.appContentScrollHeight).toBeGreaterThan(check.appContentClientHeight);
    expect(check.appContentScrollTop).toBe(0);
    expect(check.h1Top).toBeGreaterThanOrEqual(check.topbarBottom);
  });
});
