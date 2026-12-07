import { randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'
import type { APIRequestContext, Locator, Page } from '@playwright/test'
import type { GoodsReceipt, Item, Partner, PurchaseOrder, Warehouse } from '../src/api/types'

type Account = 'admin' | 'purchase' | 'sales' | 'warehouse'
type Fixtures = { items: Item[]; supplier: Partner; customer: Partner; warehouse: Warehouse }
const home = { admin: '관리자', purchase: '구매담당', sales: '영업담당', warehouse: '창고담당' }
const button = (scope: Page | Locator, name: string) => scope.getByRole('button', { name: new RegExp(`^(?:plus )?${name}$`) })
const link = (scope: Page | Locator, name: string) => scope.getByRole('link', { name, exact: true })

async function login(page: Page, account: Account) {
  await page.goto('/')
  const logout = page.getByRole('button', { name: '로그아웃' })
  await expect(logout.or(button(page, account))).toBeVisible()
  if (await logout.isVisible()) await logout.click()
  await button(page, account).click()
  await button(page, '로그인').click()
  await expect(page.locator('header')).toContainText(home[account])
}

async function accountApi(request: APIRequestContext, username: Account) {
  const login = await request.post('/api/auth/login', { data: { username, password: `${username}1234` } })
  expect(login.ok(), `Login for ${username}`).toBeTruthy()
  const { accessToken } = await login.json()
  return async <T>(path: string, data?: object): Promise<T> => {
    const response = await request.fetch(`/api${path}`, {
      method: data === undefined ? 'GET' : 'POST', data, headers: { Authorization: `Bearer ${accessToken}` },
    })
    expect(response.ok(), `${path} ${await response.text()}`).toBeTruthy()
    return response.json()
  }
}

async function fixtures(request: APIRequestContext, count: number): Promise<Fixtures> {
  const api = await accountApi(request, 'admin')
  const run = randomUUID().slice(0, 12)
  const items = await Promise.all(Array.from({ length: count }, (_, index) => api<Item>('/items', {
    code: `E2E-${run}-${index}`, name: `E2E 품목 ${run}-${index}`, unit: 'EA', purchasePrice: 100, salesPrice: 200, safetyStock: 0, active: true,
  })))
  const businessNo = () => String(BigInt(`0x${randomUUID().replaceAll('-', '').slice(0, 16)}`) % 9_000_000_000_000_000_000n + 1_000_000_000_000_000_000n)
  const supplier = await api<Partner>('/partners', { name: `E2E 공급사 ${run}`, type: 'SUPPLIER', businessNo: businessNo(), active: true })
  const customer = await api<Partner>('/partners', { name: `E2E 고객 ${run}`, type: 'CUSTOMER', businessNo: businessNo(), active: true })
  // Reuse an active warehouse identity. Every stock assertion concerns the newly created item IDs.
  const [warehouse] = await api<Warehouse[]>('/warehouses?active=true')
  expect(warehouse).toBeDefined()
  return { items, supplier, customer, warehouse }
}

async function select(scope: Page | Locator, label: string, option: string, index = 0, search = true) {
  const combo = scope.getByRole('combobox', { name: label, exact: true }).nth(index)
  await combo.click()
  if (search) await combo.fill(option)
  // Ant Select renders its dropdown in a portal outside the modal or form.
  const page = 'page' in scope ? scope.page() : scope
  await page.locator('.ant-select-dropdown:not(.ant-select-dropdown-hidden)').getByText(option, { exact: !search }).click()
}

async function stock(page: Page, item: Item, expected: { total: number; reserved?: number; available?: number }) {
  await page.goto(`/stocks?keyword=${encodeURIComponent(item.code)}`)
  const row = page.getByRole('row').filter({ hasText: item.code })
  const desired: [string, number | undefined][] = [['합계', expected.total], ['예약', expected.reserved], ['가용', expected.available]]
  for (const [label, value] of desired) {
    if (value === undefined) continue
    const header = page.getByRole('columnheader', { name: label, exact: true }).first()
    await expect(header).toBeVisible()
    const index = await header.evaluate((element) => (element as HTMLTableCellElement).cellIndex)
    await expect(row.getByRole('cell').nth(index)).toHaveText(String(value))
  }
}

async function createOrder(page: Page, data: Fixtures, kind: 'purchase' | 'sales', quantities: number[]) {
  const sales = kind === 'sales'
  const label = sales ? '수주' : '발주'
  const path = `/${kind}-orders`
  await page.goto(`${path}/new`)
  await select(page, sales ? '고객 검색' : '공급사 검색', sales ? data.customer.name : data.supplier.name)
  for (const [index, quantity] of quantities.entries()) {
    if (index) await button(page, '라인 추가').click()
    const item = data.items[index]
    const combo = page.getByRole('combobox', { name: '품목 검색', exact: true }).nth(index)
    await combo.click()
    await combo.fill(item.code)
    await page.locator('.ant-select-dropdown:not(.ant-select-dropdown-hidden)').getByText(`${item.code} · ${item.name}`, { exact: true }).click()
    await page.getByRole('spinbutton', { name: /^(?:\* )?수량$/ }).nth(index).fill(String(quantity))
  }
  if (sales) await expect(page.getByText('가용 10 · 저장 가능, 확정 불가')).toBeVisible()
  await button(page, '저장').click()
  await expect(page.getByRole('heading', { name: new RegExp(sales ? '^SO-' : '^PO-') })).toBeVisible()
  await expect(page.getByText(`${label} 정보`, { exact: true })).toBeVisible()
  return page.url()
}

async function processOrder(page: Page, label: '입고' | '출고', warehouse: Warehouse, quantities: (number | undefined)[], items: Item[]) {
  await button(page, `${label} 처리`).click()
  const dialog = page.getByRole('dialog', { name: new RegExp(`^${label} 처리`) })
  await select(dialog, '창고 선택', warehouse.name, 0, false)
  for (const [index, quantity] of quantities.entries()) {
    if (quantity !== undefined) await dialog.getByRole('spinbutton', { name: `${items[index].name} ${label}수량` }).fill(String(quantity))
  }
  await button(dialog, `${label} 확정`).click()
  await expect(dialog).not.toBeVisible()
}

async function seedTen(request: APIRequestContext, data: Fixtures) {
  const admin = await accountApi(request, 'admin')
  const day = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date())
  const purchase = await admin<PurchaseOrder>('/purchase-orders', {
    supplierId: data.supplier.id, orderDate: day, lines: [{ itemId: data.items[0].id, quantity: 10, unitPrice: 100 }],
  })
  await admin<PurchaseOrder>(`/purchase-orders/${purchase.id}/confirm`, {})
  await admin<GoodsReceipt>(`/purchase-orders/${purchase.id}/receipts`, {
    warehouseId: data.warehouse.id, receiptDate: day, lines: [{ purchaseOrderLineId: purchase.lines[0].id, quantity: 10 }],
  })
}

async function reserveAndShip(page: Page, request: APIRequestContext, data: Fixtures, checkRejection: boolean) {
  await seedTen(request, data)
  await login(page, 'sales')
  const orderURL = await createOrder(page, data, 'sales', [11])
  if (checkRejection) {
    const response = page.waitForResponse((result) => result.url().endsWith('/confirm') && result.request().method() === 'POST')
    await button(page, '확정').click()
    const result = await response
    expect(result.status()).toBe(400)
    const error = await result.json()
    expect(error.code).toBe('INSUFFICIENT_STOCK')
    await expect(page.getByText(error.message, { exact: true })).toBeVisible()
  }
  await button(page, '수정').click()
  await page.getByRole('spinbutton', { name: /^(?:\* )?수량$/ }).fill('6')
  await button(page, '저장').click()
  await expect(page).toHaveURL(orderURL)
  await button(page, '확정').click()
  await expect(page.locator('main .ant-tag').filter({ hasText: /^확정$/ })).toBeVisible()
  await stock(page, data.items[0], { total: 10, reserved: 6, available: 4 })
  await login(page, 'warehouse')
  await page.goto(orderURL)
  await processOrder(page, '출고', data.warehouse, [4], data.items)
  await expect(page.getByText('부분 처리', { exact: true })).toBeVisible()
  const document = page.getByRole('link', { name: /^SH-/ })
  await expect(document).toHaveCount(1)
  const shipmentURL = new URL((await document.getAttribute('href'))!, page.url()).href
  await stock(page, data.items[0], { total: 6, reserved: 2, available: 4 })
  return { orderURL, shipmentURL }
}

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
    await expect(button(page, '발주 등록')).toHaveCount(account === 'admin' || account === 'purchase' ? 1 : 0)
    await page.goto('/sales-orders')
    await expect(page.getByRole('heading', { name: '수주 목록' })).toBeVisible()
    await expect(button(page, '수주 등록')).toHaveCount(account === 'admin' || account === 'sales' ? 1 : 0)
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
