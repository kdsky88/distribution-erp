import { Button, Card, Checkbox, DatePicker, Empty, Form, Input, Result, Select, Skeleton, Space, Table, Tag } from 'antd'
import type { TableProps } from 'antd'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import type { ReactNode } from 'react'
import dayjs from 'dayjs'
import type { Dayjs } from 'dayjs'
import { get } from '../api/client'
import type { AuditAction, LedgerType, OrderStatus, Page, PartnerType, Role } from '../api/types'

export const roles: Record<Role, string> = { ADMIN: '관리자', PURCHASE: '구매담당', SALES: '영업담당', WAREHOUSE: '창고담당' }
export const partners: Record<PartnerType, string> = { SUPPLIER: '공급사', CUSTOMER: '고객', BOTH: '겸용' }
export const statuses: Record<OrderStatus, string> = { DRAFT: '초안', CONFIRMED: '확정', PARTIAL: '부분 처리', COMPLETED: '완료', CLOSED: '잔량 마감', CANCELLED: '취소' }
const statusColors: Record<OrderStatus, string> = { DRAFT: 'default', CONFIRMED: 'blue', PARTIAL: 'orange', COMPLETED: 'green', CLOSED: 'purple', CANCELLED: 'red' }
export const ledgerTypes: Record<LedgerType, string> = { RECEIPT: '입고', SHIPMENT: '출고', TRANSFER_IN: '이동 입고', TRANSFER_OUT: '이동 출고', ADJUSTMENT: '조정', SALES_RETURN: '판매 반품', PURCHASE_RETURN: '구매 반품' }
const ledgerColors: Record<LedgerType, string> = { RECEIPT: 'green', SHIPMENT: 'red', TRANSFER_IN: 'cyan', TRANSFER_OUT: 'cyan', ADJUSTMENT: 'purple', SALES_RETURN: 'lime', PURCHASE_RETURN: 'volcano' }
export const auditActions: Record<AuditAction, string> = { CREATE: '생성', UPDATE: '수정', DEACTIVATE: '비활성화', CONFIRM: '확정', CANCEL: '취소', CLOSE: '마감', LOGIN_SUCCESS: '로그인 성공', LOGIN_FAILURE: '로그인 실패' }

export const options = (labels: Record<string, string>) => Object.entries(labels).map(([value, label]) => ({ value, label }))
export const number = (value: number) => value.toLocaleString('ko-KR')
export const money = (value: number) => `${number(value)}원`
export const timestamp = (value: string) => new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul', dateStyle: 'short', timeStyle: 'short' }).format(new Date(value))
export const today = () => dayjs(new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date()))
export const num = { min: 0, precision: 0, formatter: (value: string | number | undefined) => value === undefined ? '' : String(value).replace(/\B(?=(\d{3})+(?!\d))/g, ','), parser: (value: string | undefined) => (value ?? '').replaceAll(',', '') }
export const required = [{ required: true }]
export const requiredText = [{ required: true, whitespace: true }]

export function StatusTag({ status }: { status: OrderStatus }) {
  return <Tag color={statusColors[status]}>{statuses[status]}</Tag>
}

export function LedgerTag({ type }: { type: LedgerType }) {
  return <Tag color={ledgerColors[type]}>{ledgerTypes[type]}</Tag>
}

export function Signed({ value }: { value: number }) {
  return <span className={value < 0 ? 'negative' : value > 0 ? 'positive' : undefined}>{value > 0 ? '+' : ''}{number(value)}</span>
}

export function Heading({ title, action }: { title: string; action?: ReactNode }) {
  return <div className="heading"><h1>{title}</h1>{action}</div>
}

export function LoadError({ retry }: { retry: () => void }) {
  return <Result status="error" title="데이터를 불러오지 못했습니다" extra={<Button onClick={retry}>다시 시도</Button>} />
}

export function useList<T>(path: string, options: { array?: boolean; filterKeys?: string[]; fetchPage?: (params: Record<string, string | number>, signal: AbortSignal) => Promise<Page<T>> } = {}) {
  const [search, setSearch] = useSearchParams()
  const filters = Object.fromEntries([...search].filter(([key]) => key !== 'page' && (options.filterKeys?.includes(key) ?? true)))
  const page = Math.min(Math.max(0, Number.parseInt(search.get('page') ?? '0', 10) || 0), 1_000_000)
  const query = useQuery({
    queryKey: [path, 'list', filters, options.array ? 0 : page],
    queryFn: async ({ signal }) => {
      if (!options.array) {
        const params = { ...filters, page, size: 20 }
        const fetchPage = options.fetchPage ?? ((p, s) => get<Page<T>>(path, p, s))
        const result = await fetchPage(params, signal)
        if (page > 0 && page >= result.totalPages) {
          const last = Math.max(0, result.totalPages - 1)
          return fetchPage({ ...params, page: last }, signal)
        }
        return result
      }
      const rows = await get<T[]>(path, filters, signal)
      return { content: rows, totalElements: rows.length, page: 0, size: rows.length, totalPages: 1 }
    },
    placeholderData: keepPreviousData,
  })
  const searchFilters = (values: Record<string, string | number | boolean | undefined>) => {
    const next = new URLSearchParams()
    Object.entries(values).forEach(([key, value]) => {
      if (value !== undefined && value !== '' && value !== false) next.set(key, String(value))
    })
    setSearch(next)
  }
  const setPage = (value: number) => {
    const next = new URLSearchParams(search)
    if (value > 1) next.set('page', String(value - 1))
    else next.delete('page')
    setSearch(next)
  }
  return { query, filters, searchFilters, pagination: options.array ? false as const : {
    current: query.data?.page !== undefined && !query.isPlaceholderData ? query.data.page + 1 : page + 1,
    pageSize: 20, total: query.data?.totalElements ?? 0, showSizeChanger: false, showTotal: (total: number) => `총 ${number(total)}건`, onChange: setPage,
  } }
}

export function Filters({ values, submit, children }: {
  values: Record<string, string>
  submit: (values: Record<string, string | number | boolean | undefined>) => void
  children: ReactNode
}) {
  const { from, to, ...rest } = values
  return <Form key={JSON.stringify(values)} layout="inline" className="filters" initialValues={{
    ...rest,
    lowStockOnly: rest.lowStockOnly === 'true',
    progress: rest.progress === 'true',
    ...Object.fromEntries(Object.entries(rest).filter(([key, value]) => key.endsWith('Id') && /^\d+$/.test(value)).map(([key, value]) => [key, Number(value)])),
    from: from ? dayjs(from) : undefined, to: to ? dayjs(to) : undefined,
  }} onFinish={({ from: start, to: end, keyword, ...other }: Record<string, unknown>) => {
    submit({ ...other as Record<string, string | number | boolean | undefined>, keyword: typeof keyword === 'string' ? keyword.trim() : undefined, from: (start as Dayjs | undefined)?.format('YYYY-MM-DD'), to: (end as Dayjs | undefined)?.format('YYYY-MM-DD') })
  }}>
    {children}
    <Form.Item><Space><Button type="primary" htmlType="submit">검색</Button><Button onClick={() => submit({})}>초기화</Button></Space></Form.Item>
  </Form>
}

export const Keyword = ({ placeholder = '검색어' }: { placeholder?: string }) => <Form.Item name="keyword"><Input placeholder={placeholder} aria-label={placeholder} allowClear /></Form.Item>
export const ActiveFilter = () => <Form.Item name="active"><Select className="filter-select" aria-label="사용 여부" placeholder="사용 여부" allowClear options={options({ true: '사용', false: '비활성' })} /></Form.Item>
export const Dates = () => <>
  <Form.Item name="from"><DatePicker placeholder="시작일" format="YYYY-MM-DD" /></Form.Item>
  <Form.Item name="to" dependencies={['from']} rules={[({ getFieldValue }) => ({ validator: (_, value: Dayjs | undefined) => getFieldValue('from') && value?.isBefore(getFieldValue('from'), 'day') ? Promise.reject(new Error('시작일 이후를 선택하세요.')) : Promise.resolve() })]}><DatePicker placeholder="종료일" format="YYYY-MM-DD" /></Form.Item>
</>
export const LowStockFilter = () => <Form.Item name="lowStockOnly" valuePropName="checked"><Checkbox>안전재고 미달만</Checkbox></Form.Item>

export function ListTable<T extends object>({ list, table, children }: {
  list: ReturnType<typeof useList<T>>
  table: TableProps<T>
  children?: ReactNode
}) {
  return <Card>{children}{list.query.isError ? <LoadError retry={() => void list.query.refetch()} /> :
    <Table<T> dataSource={list.query.data?.content} loading={list.query.isFetching} pagination={list.pagination}
      locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} /> }} scroll={{ x: 'max-content' }} {...table} />}</Card>
}

export function DetailState({ pending, retry }: { pending: boolean; retry: () => void }) {
  return pending ? <Card><Skeleton active /></Card> : <LoadError retry={retry} />
}
