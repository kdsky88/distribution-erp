import { Button, Checkbox, Form, Select } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { Link, useNavigate } from 'react-router-dom'
import { fetchOrderPage, orderConfig, partnerName } from '../../api/orders'
import type { Order, OrderKind } from '../../api/orders'
import type { OrderStatus } from '../../api/types'
import { useCan } from '../../auth/permissions'
import { Heading, money, options, statuses, StatusTag } from '../../components/common'
import { Dates, Filters, Keyword, ListTable, useList } from '../../components/list'
import { PartnerSelect } from '../../components/selects'

export function Orders({ kind }: { kind: OrderKind }) {
  const config = orderConfig[kind]
  const navigate = useNavigate()
  const canWrite = useCan(config.writePermission)
  const list = useList<Order>(config.path, {
    filterKeys: ['keyword', 'status', 'progress', config.partnerId, 'from', 'to'],
    fetchPage: (params, signal) => fetchOrderPage(config.path, params, signal),
  })
  return (
    <>
      <Heading
        title={`${config.label} 목록`}
        action={
          canWrite && (
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => navigate(`${config.path}/new`)}
            >
              {config.label} 등록
            </Button>
          )
        }
      />
      <ListTable
        list={list}
        table={{
          rowKey: 'id',
          columns: [
            {
              title: `${config.label}번호`,
              dataIndex: 'orderNo',
              render: (value: string, row) => <Link to={`${config.path}/${row.id}`}>{value}</Link>,
            },
            { title: config.partner, key: 'partner', render: (_, row) => partnerName(row) },
            { title: `${config.label}일`, dataIndex: 'orderDate' },
            { title: '납기일', dataIndex: 'dueDate' },
            {
              title: '상태',
              dataIndex: 'status',
              render: (status: OrderStatus) => <StatusTag status={status} />,
            },
            { title: '합계', dataIndex: 'totalAmount', align: 'right', render: money },
            { title: '작성자', dataIndex: 'createdBy' },
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          <Keyword placeholder={`문서번호 또는 ${config.partner}`} />
          <Form.Item name="status">
            <Select
              className="filter-select"
              options={options(statuses)}
              placeholder="상태"
              allowClear
            />
          </Form.Item>
          <Form.Item name="progress" valuePropName="checked">
            <Checkbox>진행 중</Checkbox>
          </Form.Item>
          <Form.Item name={config.partnerId}>
            <PartnerSelect type={config.partnerType} active={false} allowClear />
          </Form.Item>
          <Dates />
        </Filters>
      </ListTable>
    </>
  )
}
