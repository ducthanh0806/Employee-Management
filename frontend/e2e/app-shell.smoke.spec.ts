import { expect, test, type Page } from '@playwright/test';

async function setupMockApi(page: Page) {
  await page.addInitScript(() => {
    window.localStorage.setItem('ems_auth_token', 'e2e-mock-token');
    window.localStorage.setItem('app_language', 'vi');
    window.localStorage.removeItem('app_sidebar_collapsed');
  });

  const departments = [
    { id: 1, code: 'IT', name: 'Công nghệ thông tin', description: 'Kỹ thuật phần mềm', employeeCount: 15 },
    { id: 2, code: 'HR', name: 'Nhân sự', description: 'Quản trị nhân lực', employeeCount: 10 },
  ];

  const positions = [
    { id: 1, code: 'DEV', name: 'Lập trình viên', description: 'Phát triển hệ thống', employeeCount: 18 },
    { id: 2, code: 'HR', name: 'Chuyên viên Nhân sự', description: 'Tuyển dụng & C&B', employeeCount: 7 },
  ];

  const employees = Array.from({ length: 25 }, (_, index) => {
    const id = index + 1;
    const isResigned = id === 25;
    return {
      id,
      employeeCode: `EMP${String(id).padStart(3, '0')}`,
      fullName: `Nhân viên Kiểm thử ${String(id).padStart(2, '0')}`,
      dateOfBirth: '1995-05-15',
      gender: id % 2 === 0 ? 'FEMALE' : 'MALE',
      phone: `0901234${String(id).padStart(3, '0')}`,
      email: `emp${id}@company.local`,
      address: 'TP. Hồ Chí Minh',
      departmentId: id % 2 === 0 ? 2 : 1,
      departmentCode: id % 2 === 0 ? 'HR' : 'IT',
      departmentName: id % 2 === 0 ? 'Nhân sự' : 'Công nghệ thông tin',
      positionId: id % 2 === 0 ? 2 : 1,
      positionCode: id % 2 === 0 ? 'HR' : 'DEV',
      positionName: id % 2 === 0 ? 'Chuyên viên Nhân sự' : 'Lập trình viên',
      hireDate: '2022-01-10',
      resignedDate: isResigned ? '2026-10-01' : null,
      status: isResigned ? 'RESIGNED' : 'ACTIVE',
      role: 'EMPLOYEE',
      avatar: null,
      baseSalary: 18000000,
    };
  });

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

    if (pathname === '/departments') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(departments),
      });
    }

    if (pathname === '/positions') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(positions),
      });
    }

    if (pathname === '/employees/admin-accounts') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify([
          { id: 1, username: 'ADMIN001', displayName: 'Nguyễn Quản Trị', role: 'ADMIN' },
        ]),
      });
    }

    if (pathname === '/employees') {
      const pageNum = Number(url.searchParams.get('page') ?? '0');
      const size = Number(url.searchParams.get('size') ?? '20');
      const start = pageNum * size;
      const content = employees.slice(start, start + size);
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          content,
          totalElements: employees.length,
          totalPages: Math.ceil(employees.length / size),
          number: pageNum,
          size,
        }),
      });
    }

    if (pathname === '/notifications') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ unreadCount: 2, items: [] }),
      });
    }

    if (pathname === '/leave' || pathname === '/password-reset-requests') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          content: [],
          totalElements: 1,
          totalPages: 1,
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
  });
}

test.describe('App Shell Smoke Tests', () => {
  test('1280px desktop: no body scroll, pagination visible, last-row menu not clipped and closes on scroll', async ({
    page,
  }) => {
    await setupMockApi(page);
    await page.setViewportSize({ width: 1280, height: 800 });
    await page.goto('/employees');

    await expect(page.locator('h1')).toContainText('Nhân viên');
    await expect(page.locator('tbody tr')).toHaveCount(10);

    // Body does not scroll
    const bodyScrollCheck = await page.evaluate(() => ({
      docScrollHeight: document.documentElement.scrollHeight,
      viewportHeight: window.innerHeight,
    }));
    expect(bodyScrollCheck.docScrollHeight).toBeLessThanOrEqual(
      bodyScrollCheck.viewportHeight + 1,
    );

    // Sidebar is pinned; hamburger button is hidden
    await expect(page.locator('#main-sidebar-nav')).toBeVisible();
    await expect(page.locator('.topbar-menu-btn')).toBeHidden();

    // Pagination bar is visible inside the viewport without body scrolling
    const pagination = page.locator('.data-table-footer .pagination');
    await expect(pagination).toBeVisible();
    const paginationBox = await pagination.boundingBox();
    expect(paginationBox).not.toBeNull();
    expect(paginationBox!.y + paginationBox!.height).toBeLessThanOrEqual(800 + 1);

    // Scroll table to bottom and open last row "..." menu
    const scrollRegion = page.locator('.data-table-scroll');
    await scrollRegion.evaluate((el) => {
      el.scrollTop = el.scrollHeight;
    });

    const lastRowMenuBtn = page.locator('tbody tr').last().locator('.row-action-menu-btn');
    await lastRowMenuBtn.click();

    const dropdown = page.locator('.row-action-dropdown');
    await expect(dropdown).toBeVisible();

    const dropdownBox = await dropdown.boundingBox();
    expect(dropdownBox).not.toBeNull();
    expect(dropdownBox!.y).toBeGreaterThanOrEqual(0);
    expect(dropdownBox!.x).toBeGreaterThanOrEqual(0);
    expect(dropdownBox!.y + dropdownBox!.height).toBeLessThanOrEqual(800);
    expect(dropdownBox!.x + dropdownBox!.width).toBeLessThanOrEqual(1280);

    // Scrolling the table container closes the portal menu instead of letting it drift
    await scrollRegion.evaluate((el) => {
      el.scrollTop = Math.max(0, el.scrollTop - 120);
    });
    await expect(dropdown).toHaveCount(0);
  });

  test('390px mobile: drawer opens/closes with Esc, resize past 1024px clears overlay, pagination & scroll hint visible', async ({
    page,
  }) => {
    await setupMockApi(page);
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto('/employees');

    await expect(page.locator('h1')).toContainText('Nhân viên');
    await expect(page.locator('tbody tr')).toHaveCount(10);

    const menuBtn = page.locator('.topbar-menu-btn');
    await expect(menuBtn).toBeVisible();

    // Open drawer and dismiss with Escape
    await menuBtn.click();
    await expect(page.locator('#main-sidebar-nav.open')).toBeVisible();
    await expect(page.locator('.sidebar-backdrop')).toBeVisible();

    await page.keyboard.press('Escape');
    await expect(page.locator('#main-sidebar-nav.open')).toHaveCount(0);
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);

    // Re-open drawer then resize across 1024px breakpoint -> overlay must clear cleanly
    await menuBtn.click();
    await expect(page.locator('.sidebar-backdrop')).toBeVisible();

    await page.setViewportSize({ width: 1280, height: 800 });
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);
    await expect(page.locator('#main-sidebar-nav.open')).toHaveCount(0);
    await expect(page.locator('#main-sidebar-nav')).toBeVisible();

    // Return to 390px -> drawer stays closed, no stuck overlay, scroll hint & pagination intact
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);
    await expect(page.locator('.data-table-scroll-wrap.can-scroll-right')).toBeVisible();
    await expect(page.locator('.data-table-footer .pagination')).toBeVisible();

    const bodyScrollCheck = await page.evaluate(() => ({
      docScrollHeight: document.documentElement.scrollHeight,
      viewportHeight: window.innerHeight,
    }));
    expect(bodyScrollCheck.docScrollHeight).toBeLessThanOrEqual(
      bodyScrollCheck.viewportHeight + 1,
    );
  });
});
