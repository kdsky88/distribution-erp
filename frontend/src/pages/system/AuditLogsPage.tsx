import { Form, InputNumber, Select, Tag } from 'antd'
import { Link } from 'react-router-dom'
import type { AuditAction, AuditLog } from '../../api/types'
import { auditActions, Heading, options, timestamp } from '../../components/common'
import { Dates, Filters, ListTable, useList } from '../../components/list'
import { UserSelect } from '../../components/selects'

const targets: Record<string, { label: string; path?: string; direct?: boolean }> = {
  USER: { label: '사용자', path: '/users' },
  ITEM: { label: '품목', path: '/items' },
  PARTNER: { label: '거래처', path: '/partners' },
  WAREHOUSE: { label: '창고', path: '/warehouses' },
  PURCHASE_ORDER: { label: '발주', path: '/purchase-orders', direct: true },
  SALES_ORDER: { label: '수주', path: '/sales-orders', direct: true },
  GOODS_RECEIPT: { label: '입고 전표', path: '/goods-receipts' },
  SHIPMENT: { label: '출고 전표', path: '/shipments' },
  SALES_RETURN: { label: '판매 반품', path: '/sales-returns' },
  PURCHASE_RETURN: { label: '구매 반품', path: '/purchase-returns' },
  STOCK_TRANSFER: { label: '이동 전표', path: '/stock-transfers' },
  STOCK_ADJUSTMENT: { label: '조정 전표', path: '/stock-adjustments' },
}

function targetLink(row: AuditLog) {
  const target = targets[row.targetType]
  const label = `${target?.label ?? row.targetType}${row.targetId == null ? '' : ` #${row.targetId}`}`
  const url =
    target?.path && row.targetId != null
      ? `${target.path}${target.direct ? '/' : '?record='}${row.targetId}`
      : undefined
  return url ? <Link to={url}>{label}</Link> : label
}

export function AuditLogsPage() {
  const list = useList<AuditLog>('/audit-logs', {
    filterKeys: ['userId', 'action', 'targetType', 'targetId', 'from', 'to'],
  })
  return (
    <>
      <Heading title="감사 로그" />
      <ListTable
        list={list}
        table={{
          rowKey: 'id',
          expandable: {
            rowExpandable: (row) => Boolean(row.detail),
            expandedRowRender: (row) => (
              <pre className="audit-json">{JSON.stringify(row.detail, null, 2)}</pre>
            ),
          },
          columns: [
            { title: '일시', dataIndex: 'createdAt', render: timestamp },
            { title: '사용자', dataIndex: 'username' },
            {
              title: '행위',
              dataIndex: 'action',
              render: (action: AuditAction) => <Tag>{auditActions[action]}</Tag>,
            },
            { title: '대상', key: 'target', render: (_, row) => targetLink(row) },
            {
              title: '요약',
              dataIndex: 'detail',
              ellipsis: true,
              width: 360,
              render: (value?: AuditLog['detail']) => {
                if (!value) return '—'
                if (typeof value.summary === 'string') return value.summary
                return Object.entries(value)
                  .slice(0, 3)
                  .map(
                    ([key, field]) =>
                      `${key} ${typeof field === 'object' ? JSON.stringify(field) : String(field)}`,
                  )
                  .join(' · ')
              },
            },
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          <Form.Item name="userId">
            <UserSelect allowClear />
          </Form.Item>
          <Form.Item name="action">
            <Select
              className="filter-select"
              placeholder="행위"
              allowClear
              options={options(auditActions)}
            />
          </Form.Item>
          <Form.Item name="targetType">
            <Select
              className="filter-select"
              placeholder="대상 유형"
              allowClear
              options={Object.entries(targets).map(([value, target]) => ({
                value,
                label: target.label,
              }))}
            />
          </Form.Item>
          <Form.Item name="targetId">
            <InputNumber min={1} precision={0} placeholder="대상 ID" />
          </Form.Item>
          <Dates />
        </Filters>
      </ListTable>
    </>
  )
}
