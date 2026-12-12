import { randomUUID } from 'node:crypto'
import { expect } from '@playwright/test'
import type { APIRequestContext, Locator, Page } from '@playwright/test'
import type { GoodsReceipt, Item, Partner, PurchaseOrder, Warehouse } from '../src/api/types'

type Account = 'admin' | 'purchase' | 'sales' | 'warehouse'
type Fixtures = { items: Item[]; supplier: Partner; customer: Partner; warehouse: Warehouse }
const home = { admin: '관리자', purchase: '구매담당', sales: '영업담당', warehouse: '창고담당' }
export const button = (scope: Page | Locator, name: string) =>
  scope.getByRole('button', { name: new RegExp(`^(?:plus )?${name}$`) })
export const link = (scope: Page | Locator, name: string) =>
  scope.getByRole('link', { name, exact: true })

export async function login(page: Page, account: Account) {
  await page.goto('/')
  const logout = page.getByRole('button', { name: '로그아웃' })
  await expect(logout.or(button(page, account))).toBeVisible()
  if (await logout.isVisible()) await logout.click()
  await button(page, account).click()
  await button(page, '로그인').click()
  await expect(page.locator('header')).toContainText(home[account])
}

async function accountApi(request: APIRequestContext, username: Account) {
  const login = await request.post('/api/auth/login', {
    data: { username, password: `${username}1234` },
  })
  expect(login.ok(), `Login for ${username}`).toBeTruthy()
  const { accessToken } = await login.json()
  return async <T>(path: string, data?: object): Promise<T> => {
    const response = await request.fetch(`/api${path}`, {
      method: data === undefined ? 'GET' : 'POST',
      data,
      headers: { Authorization: `Bearer ${accessToken}` },
    })
    expect(response.ok(), `${path} ${await response.text()}`).toBeTruthy()
    return response.json()
  }
}

export async function fixtures(request: APIRequestContext, count: number): Promise<Fixtures> {
  const api = await accountApi(request, 'admin')
  const run = randomUUID().slice(0, 12)
  const items = await Promise.all(
    Array.from({ length: count }, (_, index) =>
      api<Item>('/items', {
        code: `E2E-${run}-${index}`,
        name: `E2E 품목 ${run}-${index}`,
        unit: 'EA',
        purchasePrice: 100,
        salesPrice: 200,
        safetyStock: 0,
        active: true,
      }),
    ),
  )
  const businessNo = () =>
    String(
      (BigInt(`0x${randomUUID().replaceAll('-', '').slice(0, 16)}`) % 9_000_000_000_000_000_000n) +
        1_000_000_000_000_000_000n,
    )
  const supplier = await api<Partner>('/partners', {
    name: `E2E 공급사 ${run}`,
    type: 'SUPPLIER',
    businessNo: businessNo(),
    active: true,
  })
  const customer = await api<Partner>('/partners', {
    name: `E2E 고객 ${run}`,
    type: 'CUSTOMER',
    businessNo: businessNo(),
    active: true,
  })
  // Reuse an active warehouse identity. Every stock assertion concerns the newly created item IDs.
  const [warehouse] = await api<Warehouse[]>('/warehouses?active=true')
  expect(warehouse).toBeDefined()
  return { items, supplier, customer, warehouse }
}

async function select(
  scope: Page | Locator,
  label: string,
  option: string,
  { index = 0, query = option }: { index?: number; query?: string | null } = {},
) {
  const combo = scope.getByRole('combobox', { name: label, exact: true }).nth(index)
  await combo.click()
  await expect(combo).toHaveAttribute('aria-expanded', 'true')
  if (query !== null) await combo.fill(query)

  const listId = await combo.getAttribute('aria-controls')
  if (!listId) throw new Error(`Missing listbox ID for Select: ${label}`)
  const page = 'page' in scope ? scope.page() : scope
  // Virtualized Ant Select renders the ARIA listbox beside the clickable options.
  const dropdown = page.locator('.ant-select-dropdown').filter({
    has: page.locator(`[id=${JSON.stringify(listId)}]`),
  })
  await dropdown.locator('.ant-select-item-option').getByText(option, { exact: true }).click()
}

export async function stock(
  page: Page,
  item: Item,
  expected: { total: number; reserved?: number; available?: number },
) {
  await page.goto(`/stocks?keyword=${encodeURIComponent(item.code)}`)
  const row = page.getByRole('row').filter({ hasText: item.code })
  const desired: [string, number | undefined][] = [
    ['합계', expected.total],
    ['예약', expected.reserved],
    ['가용', expected.available],
  ]
  for (const [label, value] of desired) {
    if (value === undefined) continue
    const header = page.getByRole('columnheader', { name: label, exact: true }).first()
    await expect(header).toBeVisible()
    const index = await header.evaluate((element) => (element as HTMLTableCellElement).cellIndex)
    await expect(row.getByRole('cell').nth(index)).toHaveText(String(value))
  }
}

export async function createOrder(
  page: Page,
  data: Fixtures,
  kind: 'purchase' | 'sales',
  quantities: number[],
) {
  const sales = kind === 'sales'
  const label = sales ? '수주' : '발주'
  const path = `/${kind}-orders`
  await page.goto(`${path}/new`)
  await select(
    page,
    sales ? '고객 검색' : '공급사 검색',
    sales ? data.customer.name : data.supplier.name,
  )
  for (const [index, quantity] of quantities.entries()) {
    if (index) await button(page, '라인 추가').click()
    const item = data.items[index]
    await select(page, '품목 검색', `${item.code} · ${item.name}`, { index, query: item.code })
    await page
      .getByRole('spinbutton', { name: /^(?:\* )?수량$/ })
      .nth(index)
      .fill(String(quantity))
  }
  if (sales) await expect(page.getByText('가용 10 · 저장 가능, 확정 불가')).toBeVisible()
  await button(page, '저장').click()
  await expect(
    page.getByRole('heading', { name: new RegExp(sales ? '^SO-' : '^PO-') }),
  ).toBeVisible()
  await expect(page.getByText(`${label} 정보`, { exact: true })).toBeVisible()
  return page.url()
}

export async function processOrder(
  page: Page,
  label: '입고' | '출고',
  warehouse: Warehouse,
  quantities: (number | undefined)[],
  items: Item[],
) {
  await button(page, `${label} 처리`).click()
  const dialog = page.getByRole('dialog', { name: new RegExp(`^${label} 처리`) })
  await select(dialog, '창고 선택', warehouse.name, { query: null })
  for (const [index, quantity] of quantities.entries()) {
    if (quantity !== undefined)
      await dialog
        .getByRole('spinbutton', { name: `${items[index].name} ${label}수량` })
        .fill(String(quantity))
  }
  await button(dialog, `${label} 확정`).click()
  await expect(dialog).not.toBeVisible()
}

async function seedTen(request: APIRequestContext, data: Fixtures) {
  const admin = await accountApi(request, 'admin')
  const day = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date())
  const purchase = await admin<PurchaseOrder>('/purchase-orders', {
    supplierId: data.supplier.id,
    orderDate: day,
    lines: [{ itemId: data.items[0].id, quantity: 10, unitPrice: 100 }],
  })
  await admin<PurchaseOrder>(`/purchase-orders/${purchase.id}/confirm`, {})
  await admin<GoodsReceipt>(`/purchase-orders/${purchase.id}/receipts`, {
    warehouseId: data.warehouse.id,
    receiptDate: day,
    lines: [{ purchaseOrderLineId: purchase.lines[0].id, quantity: 10 }],
  })
}

export async function reserveAndShip(
  page: Page,
  request: APIRequestContext,
  data: Fixtures,
  checkRejection: boolean,
) {
  await seedTen(request, data)
  await login(page, 'sales')
  const orderURL = await createOrder(page, data, 'sales', [11])
  if (checkRejection) {
    const response = page.waitForResponse(
      (result) => result.url().endsWith('/confirm') && result.request().method() === 'POST',
    )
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
