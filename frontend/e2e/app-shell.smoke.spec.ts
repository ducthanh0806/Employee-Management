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
  test('1280px desktop: no body scroll, inline RowActions icons, last-row tooltip not clipped, keyboard & dark mode work', async ({
    page,
  }) => {
    await setupMockApi(page);
    await page.setViewportSize({ width: 1280, height: 800 });
    await page.goto('/employees');

    await expect(page.locator('h1')).toContainText('Nhân viên');
    await expect(page.locator('tbody tr')).toHaveCount(10);
    await expect(page.locator('.row-action-menu-btn')).toHaveCount(0);

    // Body does not scroll
    const bodyScrollCheck = await page.evaluate(() => ({
      docScrollHeight: document.documentElement.scrollHeight,
      viewportHeight: window.innerHeight,
    }));
    expect(bodyScrollCheck.docScrollHeight).toBeLessThanOrEqual(
      bodyScrollCheck.viewportHeight + 1,
    );

    // Sidebar is pinned; old collapse button is gone; single ghost toggle is visible in header
    const sidebar = page.locator('#main-sidebar-nav');
    const toggleBtn = page.locator('.topbar-sidebar-toggle');
    await expect(sidebar).toBeVisible();
    await expect(page.locator('.sidebar-collapse-btn')).toHaveCount(0);
    await expect(page.locator('.topbar-menu-btn')).toHaveCount(0);
    await expect(toggleBtn).toHaveCount(1);
    await expect(toggleBtn).toBeVisible();
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Thu gọn thanh bên');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    const toggleBox = await toggleBtn.boundingBox();
    expect(toggleBox).not.toBeNull();
    expect(toggleBox!.width).toBe(36);
    expect(toggleBox!.height).toBe(36);

    // Hover & focus show portal tooltip; click collapses sidebar to 68px and updates tooltip/aria
    await toggleBtn.hover();
    const headerTooltip = page.locator('.topbar-sidebar-tooltip');
    await expect(headerTooltip).toBeVisible();
    await expect(headerTooltip).toContainText('Thu gọn thanh bên');

    await toggleBtn.click();
    await expect(sidebar).toHaveClass(/is-collapsed/);
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Mở rộng thanh bên');
    await expect(headerTooltip).toContainText('Mở rộng thanh bên');
    await expect(async () => {
      const collapsedBox = await sidebar.boundingBox();
      expect(collapsedBox).not.toBeNull();
      expect(collapsedBox!.width).toBeLessThanOrEqual(70);
    }).toPass();

    // Toggle button stays at the exact same position after sidebar collapse
    const collapsedToggleBox = await toggleBtn.boundingBox();
    expect(collapsedToggleBox).not.toBeNull();
    expect(Math.abs(collapsedToggleBox!.x - toggleBox!.x)).toBeLessThanOrEqual(1);
    expect(Math.abs(collapsedToggleBox!.y - toggleBox!.y)).toBeLessThanOrEqual(1);

    // Ctrl+B toggles sidebar back open; ignored when typing inside search input
    await page.keyboard.press('Control+b');
    await expect(sidebar).not.toHaveClass(/is-collapsed/);
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    // Tab onto toggle button -> tooltip visible without duplicate aria-describedby; Enter collapses & Space expands while keeping tooltip visible
    await page.locator('.sidebar-logout-btn').focus();
    await page.keyboard.press('Tab');
    await expect(toggleBtn).toBeFocused();
    await expect(toggleBtn).not.toHaveAttribute('aria-describedby');
    await expect(headerTooltip).toBeVisible();

    await page.keyboard.press('Enter');
    await expect(sidebar).toHaveClass(/is-collapsed/);
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    await expect(headerTooltip).toBeVisible();
    await expect(headerTooltip).toContainText('Mở rộng thanh bên');

    await page.keyboard.press('Space');
    await expect(sidebar).not.toHaveClass(/is-collapsed/);
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    await expect(headerTooltip).toBeVisible();
    await expect(headerTooltip).toContainText('Thu gọn thanh bên');

    const searchInput = page.locator('.toolbar input[type="text"], .filter-bar input[type="text"], input[type="search"]').first();
    if ((await searchInput.count()) > 0) {
      await searchInput.focus();
      await page.keyboard.press('Control+b');
      await expect(sidebar).not.toHaveClass(/is-collapsed/);
    }

    // Dismiss tooltip before checking table row tooltips
    await page.mouse.move(0, 0);
    await page.locator('h1').click();
    await expect(headerTooltip).toHaveCount(0);

    // Pagination bar is visible inside the viewport without body scrolling
    const pagination = page.locator('.data-table-footer .pagination');
    await expect(pagination).toBeVisible();
    const paginationBox = await pagination.boundingBox();
    expect(paginationBox).not.toBeNull();
    expect(paginationBox!.y + paginationBox!.height).toBeLessThanOrEqual(800 + 1);

    // Scroll table to bottom and inspect last row inline icon actions
    const scrollRegion = page.locator('.data-table-scroll');
    await scrollRegion.evaluate((el) => {
      el.scrollTop = el.scrollHeight;
    });

    const lastRow = page.locator('tbody tr').last();
    const lastRowButtons = lastRow.locator('.row-action-btn');
    await expect(lastRowButtons).toHaveCount(3);
    await expect(lastRow.locator('.row-actions-separator')).toBeVisible();
    await expect(lastRowButtons.last()).toHaveClass(/is-danger/);

    // Hover last row's last icon button -> portal tooltip visible and not clipped
    await lastRowButtons.last().hover();
    const tooltip = page.locator('.row-action-tooltip');
    await expect(tooltip).toBeVisible();

    const tooltipBox = await tooltip.boundingBox();
    expect(tooltipBox).not.toBeNull();
    expect(tooltipBox!.y).toBeGreaterThanOrEqual(0);
    expect(tooltipBox!.x).toBeGreaterThanOrEqual(0);
    expect(tooltipBox!.y + tooltipBox!.height).toBeLessThanOrEqual(800);
    expect(tooltipBox!.x + tooltipBox!.width).toBeLessThanOrEqual(1280);

    // Scrolling the table container dismisses the portal tooltip instead of letting it drift
    await scrollRegion.evaluate((el) => {
      el.scrollTop = Math.max(0, el.scrollTop - 120);
    });
    await expect(tooltip).toHaveCount(0);

    // Keyboard focus shows tooltip and Enter activates View modal
    const firstRowViewBtn = page.locator('tbody tr').first().locator('.row-action-btn').first();
    await firstRowViewBtn.focus();
    await expect(tooltip).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(page.locator('.modal')).toBeVisible();
    await page.locator('.modal-close-btn').click();
    await expect(page.locator('.modal')).toHaveCount(0);

    // Space key also activates action button
    await firstRowViewBtn.focus();
    await page.keyboard.press('Space');
    await expect(page.locator('.modal')).toBeVisible();
    await page.locator('.modal-close-btn').click();
    await expect(page.locator('.modal')).toHaveCount(0);

    // Dark mode renders action buttons, header toggle, and tooltip visibly across 1280px & 1440px
    await page.evaluate(() => {
      document.documentElement.setAttribute('data-theme', 'dark');
    });
    await firstRowViewBtn.hover();
    await expect(firstRowViewBtn).toBeVisible();
    await expect(tooltip).toBeVisible();

    await page.setViewportSize({ width: 1440, height: 900 });
    await expect(toggleBtn).toHaveCount(1);
    await expect(toggleBtn).toBeVisible();
    await toggleBtn.focus();
    await expect(headerTooltip).toBeVisible();
  });

  test('390px mobile: drawer opens/closes with Esc, resize past 1024px clears overlay, pagination & scroll hint visible', async ({
    page,
  }) => {
    await setupMockApi(page);
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto('/employees');

    await expect(page.locator('h1')).toContainText('Nhân viên');
    await expect(page.locator('tbody tr')).toHaveCount(10);

    const toggleBtn = page.locator('.topbar-sidebar-toggle');
    await expect(toggleBtn).toHaveCount(1);
    await expect(toggleBtn).toBeVisible();
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Mở menu');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');

    // Open drawer and dismiss with Escape
    await toggleBtn.click();
    await expect(page.locator('#main-sidebar-nav.open')).toBeVisible();
    await expect(page.locator('.sidebar-backdrop')).toBeVisible();
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Đóng menu');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    await page.keyboard.press('Escape');
    await expect(page.locator('#main-sidebar-nav.open')).toHaveCount(0);
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Mở menu');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');

    // Re-open drawer then resize across 1024px breakpoint -> overlay must clear cleanly and toggle switches to pinned mode
    await toggleBtn.click();
    await expect(page.locator('.sidebar-backdrop')).toBeVisible();

    await page.setViewportSize({ width: 1280, height: 800 });
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);
    await expect(page.locator('#main-sidebar-nav.open')).toHaveCount(0);
    await expect(page.locator('#main-sidebar-nav')).toBeVisible();
    await expect(toggleBtn).toHaveAttribute('aria-label', 'Thu gọn thanh bên');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    // Return to 390px -> drawer stays closed, no stuck overlay, scroll hint & pagination intact
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(page.locator('.sidebar-backdrop')).toHaveCount(0);
    await expect(page.locator('.data-table-scroll-wrap.can-scroll-right')).toBeVisible();
    await expect(page.locator('.data-table-footer .pagination')).toBeVisible();

    // Scroll horizontally to Actions column: buttons >= 32px and non-overlapping
    const scrollRegion = page.locator('.data-table-scroll');
    await scrollRegion.evaluate((el) => {
      el.scrollLeft = el.scrollWidth;
    });
    const firstRowButtons = page.locator('tbody tr').first().locator('.row-action-btn');
    const btnCount = await firstRowButtons.count();
    expect(btnCount).toBeGreaterThanOrEqual(2);
    const boxes = [];
    for (let i = 0; i < btnCount; i++) {
      const box = await firstRowButtons.nth(i).boundingBox();
      expect(box).not.toBeNull();
      expect(box!.width).toBeGreaterThanOrEqual(32);
      expect(box!.height).toBeGreaterThanOrEqual(32);
      boxes.push(box!);
    }
    for (let i = 0; i < boxes.length - 1; i++) {
      expect(boxes[i].x + boxes[i].width).toBeLessThanOrEqual(boxes[i + 1].x + 1);
    }

    const bodyScrollCheck = await page.evaluate(() => ({
      docScrollHeight: document.documentElement.scrollHeight,
      viewportHeight: window.innerHeight,
    }));
    expect(bodyScrollCheck.docScrollHeight).toBeLessThanOrEqual(
      bodyScrollCheck.viewportHeight + 1,
    );
  });
});
