import { expect, test } from '@playwright/test'
import {
  button,
  link,
  login,
  fixtures,
  createOrder,
  processOrder,
  stock,
  reserveAndShip,
} from './erp-flows'

test('E2E-1 역할별 메뉴, 등록 버튼과 직접 접근 403', async ({ page }) => {
  for (const account of ['admin', 'purchase', 'sales', 'warehouse'] as const) {
    await login(page, account)
    const menu = page.getByRole('menu').first()
    await expect(link(menu, '발주 목록')).toBeVisible()
    await expect(link(menu, '수주 목록')).toBeVisible()
    if (account === 'admin') {
      await expect(link(menu, '사용자')).toBeVisible()
      await expect(link(menu, '감사 로그')).toBeVisible()
    } else {
      await expect(link(menu, '사용자')).toHaveCount(0)
      await expect(link(menu, '감사 로그')).toHaveCount(0)
      await page.goto('/users')
      await expect(page.getByText('권한이 없습니다')).toBeVisible()
    }
    await page.goto('/purchase-orders')
    await expect(page.getByRole('heading', { name: '발주 목록' })).toBeVisible()
    await expect(button(page, '발주 등록')).toHaveCount(
      account === 'admin' || account === 'purchase' ? 1 : 0,
    )
    await page.goto('/sales-orders')
    await expect(page.getByRole('heading', { name: '수주 목록' })).toBeVisible()
    await expect(button(page, '수주 등록')).toHaveCount(
      account === 'admin' || account === 'sales' ? 1 : 0,
    )
    if (account === 'warehouse') {
      await page.goto('/sales-orders/new')
      await expect(page.getByText('권한이 없습니다')).toBeVisible()
    }
  }
})

test('E2E-2 발주 2개 라인과 부분입고, 완료, 재고 증가', async ({ page, request }) => {
  const data = await fixtures(request, 2)
  await login(page, 'purchase')
  const orderURL = await createOrder(page, data, 'purchase', [10, 5])
  await button(page, '확정').click()
  await expect(page.locator('main .ant-tag').filter({ hasText: /^확정$/ })).toBeVisible()
  await login(page, 'warehouse')
  await page.goto(orderURL)
  await processOrder(page, '입고', data.warehouse, [4, 0], data.items)
  await expect(page.getByText('부분 처리', { exact: true })).toBeVisible()
  await stock(page, data.items[0], { total: 4 })
  await page.goto(orderURL)
  await processOrder(page, '입고', data.warehouse, [], data.items)
  await expect(page.getByText('완료', { exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: /^GR-/ })).toHaveCount(2)
  await stock(page, data.items[0], { total: 10 })
  await stock(page, data.items[1], { total: 5 })
})

test('E2E-3 가용 초과 확정 거부, 예약 후 부분출고', async ({ page, request }) => {
  const data = await fixtures(request, 1)
  await reserveAndShip(page, request, data, true)
})

test('E2E-4 출고 전표 판매 반품과 수불 이력', async ({ page, request }) => {
  const data = await fixtures(request, 1)
  const { orderURL, shipmentURL } = await reserveAndShip(page, request, data, false)
  await page.goto(shipmentURL)
  await button(page, '반품 등록').click()
  const dialog = page.getByRole('dialog', { name: /^판매 반품/ })
  await expect(button(dialog, '반품 등록')).toBeDisabled()
  await dialog.getByLabel('사유').fill('E2E 판매 반품')
  await dialog.getByRole('spinbutton', { name: `${data.items[0].name} 반품수량` }).fill('3')
  await button(dialog, '반품 등록').click()
  await expect(dialog).not.toBeVisible()
  await stock(page, data.items[0], { total: 9, reserved: 2, available: 7 })
  await page.goto(`/stock-ledger?itemId=${data.items[0].id}&type=SALES_RETURN`)
  const row = page.getByRole('row').filter({ hasText: data.items[0].name })
  await expect(row.getByText('판매 반품', { exact: true })).toBeVisible()
  await expect(row.getByText('+3', { exact: true })).toBeVisible()
  await row.getByRole('link', { name: /^SR-/ }).click()
  await expect(page.getByText('E2E 판매 반품', { exact: true }).last()).toBeVisible()
  await page.goto(orderURL)
  await expect(page.getByText('부분 처리', { exact: true })).toBeVisible()
})
