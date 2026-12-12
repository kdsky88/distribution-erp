import { Button, Card, Result, Skeleton, Tag } from 'antd'
import type { ReactNode } from 'react'
import dayjs from 'dayjs'
import type { AuditAction, LedgerType, OrderStatus, PartnerType, Role } from '../api/types'

export const roles: Record<Role, string> = {
  ADMIN: '관리자',
  PURCHASE: '구매담당',
  SALES: '영업담당',
  WAREHOUSE: '창고담당',
}
export const partners: Record<PartnerType, string> = {
  SUPPLIER: '공급사',
  CUSTOMER: '고객',
  BOTH: '겸용',
}
export const statuses: Record<OrderStatus, string> = {
  DRAFT: '초안',
  CONFIRMED: '확정',
  PARTIAL: '부분 처리',
  COMPLETED: '완료',
  CLOSED: '잔량 마감',
  CANCELLED: '취소',
}
const statusColors: Record<OrderStatus, string> = {
  DRAFT: 'default',
  CONFIRMED: 'blue',
  PARTIAL: 'orange',
  COMPLETED: 'green',
  CLOSED: 'purple',
  CANCELLED: 'red',
}
export const ledgerTypes: Record<LedgerType, string> = {
  RECEIPT: '입고',
  SHIPMENT: '출고',
  TRANSFER_IN: '이동 입고',
  TRANSFER_OUT: '이동 출고',
  ADJUSTMENT: '조정',
  SALES_RETURN: '판매 반품',
  PURCHASE_RETURN: '구매 반품',
}
const ledgerColors: Record<LedgerType, string> = {
  RECEIPT: 'green',
  SHIPMENT: 'red',
  TRANSFER_IN: 'cyan',
  TRANSFER_OUT: 'cyan',
  ADJUSTMENT: 'purple',
  SALES_RETURN: 'lime',
  PURCHASE_RETURN: 'volcano',
}
export const auditActions: Record<AuditAction, string> = {
  CREATE: '생성',
  UPDATE: '수정',
  DEACTIVATE: '비활성화',
  CONFIRM: '확정',
  CANCEL: '취소',
  CLOSE: '마감',
  LOGIN_SUCCESS: '로그인 성공',
  LOGIN_FAILURE: '로그인 실패',
}

export const options = (labels: Record<string, string>) =>
  Object.entries(labels).map(([value, label]) => ({ value, label }))
export const number = (value: number) => value.toLocaleString('ko-KR')
export const money = (value: number) => `${number(value)}원`
export const timestamp = (value: string) =>
  new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Seoul',
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(new Date(value))
export const today = () =>
  dayjs(new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date()))
export const num = {
  min: 0,
  precision: 0,
  formatter: (value: string | number | undefined) =>
    value === undefined ? '' : String(value).replace(/\B(?=(\d{3})+(?!\d))/g, ','),
  parser: (value: string | undefined) => (value ?? '').replaceAll(',', ''),
}
export const required = [{ required: true }]
export const requiredText = [{ required: true, whitespace: true }]

export function StatusTag({ status }: { status: OrderStatus }) {
  return <Tag color={statusColors[status]}>{statuses[status]}</Tag>
}

export function LedgerTag({ type }: { type: LedgerType }) {
  return <Tag color={ledgerColors[type]}>{ledgerTypes[type]}</Tag>
}

export function Signed({ value }: { value: number }) {
  let colorClass: string | undefined
  if (value < 0) colorClass = 'negative'
  if (value > 0) colorClass = 'positive'
  return (
    <span className={colorClass}>
      {value > 0 ? '+' : ''}
      {number(value)}
    </span>
  )
}

export function Heading({ title, action }: { title: string; action?: ReactNode }) {
  return (
    <div className="heading">
      <h1>{title}</h1>
      {action}
    </div>
  )
}

export function LoadError({ retry }: { retry: () => void }) {
  return (
    <Result
      status="error"
      title="데이터를 불러오지 못했습니다"
      extra={<Button onClick={retry}>다시 시도</Button>}
    />
  )
}

export function DetailState({ pending, retry }: { pending: boolean; retry: () => void }) {
  return pending ? (
    <Card>
      <Skeleton active />
    </Card>
  ) : (
    <LoadError retry={retry} />
  )
}
