import { useState } from 'react'
import { Button, Card, Form, Input, InputNumber, Modal, Select, Space, Table, Tag } from 'antd'
import type { TableColumnsType } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { MovementType, StockMovement, StockMovementRequest } from '../api/types'
import { dateTime, Heading, ItemSelect, LoadError, movementLabels, options, usePage } from './shared'

const resource = 'stock/movements'
const colors: Record<MovementType, string> = { IN: 'green', OUT: 'orange', ADJUST: 'blue' }
const columns: TableColumnsType<StockMovement> = [
  { title: '일시', dataIndex: 'createdAt', render: dateTime },
  { title: '품목명', dataIndex: 'itemName' },
  { title: '유형', dataIndex: 'type', render: (type: MovementType) => <Tag color={colors[type]}>{movementLabels[type]}</Tag> },
  { title: '수량', dataIndex: 'quantity', align: 'right' },
  { title: '메모', dataIndex: 'note' },
  { title: '등록자', dataIndex: 'createdBy' },
]

function MovementForm({ onClose }: { onClose: () => void }) {
  const client = useQueryClient()
  const [form] = Form.useForm<StockMovementRequest>()
  const type = Form.useWatch('type', form)
  const save = useMutation({
    mutationFn: (values: StockMovementRequest) => api.post(`/${resource}`, values),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: [resource] })
      void client.invalidateQueries({ queryKey: ['items'] })
      void client.invalidateQueries({ queryKey: ['dashboard'] })
      onClose()
    },
  })
  return <Modal open title="입출고 등록" onCancel={onClose} onOk={() => form.submit()} okText="등록" cancelText="취소"
    confirmLoading={save.isPending} closable={!save.isPending} keyboard={!save.isPending} maskClosable={!save.isPending}
    cancelButtonProps={{ disabled: save.isPending }}>
    <Form<StockMovementRequest> layout="vertical" form={form} initialValues={{ type: 'IN', note: '' }}
      onFinish={(values) => { if (!save.isPending) save.mutate(values) }}>
      <Form.Item label="품목" name="itemId" rules={[{ required: true }]}><ItemSelect /></Form.Item>
      <Form.Item label="유형" name="type" rules={[{ required: true }]}><Select options={options(movementLabels)} /></Form.Item>
      <Form.Item label="수량" name="quantity" dependencies={['type']} rules={[
        { required: true },
        { validator: (_, value: number | undefined) => {
          if (value == null || (type === 'ADJUST' ? value !== 0 : value > 0)) return Promise.resolve()
          return Promise.reject(new Error(type === 'ADJUST' ? '0이 아닌 수량을 입력하세요.' : '0보다 큰 수량을 입력하세요.'))
        } },
      ]}><InputNumber precision={0} /></Form.Item>
      <Form.Item label="메모" name="note"><Input.TextArea rows={3} /></Form.Item>
    </Form>
  </Modal>
}

export function Stock() {
  const [itemId, setItemId] = useState<number>()
  const [type, setType] = useState<MovementType>()
  const [creating, setCreating] = useState(false)
  const { query, resetPage, pagination } = usePage<StockMovement>(resource, { itemId, type })

  return <>
    <Heading title="재고 입출고" action={<Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>입출고 등록</Button>} />
    <Card>
      <Space wrap className="filters">
        <div className="lookup-filter"><ItemSelect allowClear value={itemId} onChange={(value) => { setItemId(value); resetPage() }} /></div>
        <Select<MovementType> className="filter-select" placeholder="입출고 유형" allowClear options={options(movementLabels)} value={type}
          onChange={(value) => { setType(value); resetPage() }} />
      </Space>
      {query.isError ? <LoadError retry={() => void query.refetch()} /> :
        <Table rowKey="id" columns={columns} dataSource={query.data?.content} loading={query.isFetching} pagination={pagination} scroll={{ x: 'max-content' }} />}
    </Card>
    {creating && <MovementForm onClose={() => setCreating(false)} />}
  </>
}
