import { useState } from 'react'
import { Button, Card, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Table, Tag } from 'antd'
import type { TableColumnsType } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { Item, ItemRequest, Partner, PartnerRequest, PartnerType } from '../api/types'
import { currency, Heading, LoadError, options, partnerLabels, Search, usePage } from './shared'

function MasterTable<T extends { id: number }, Values extends object>({
  title, name, resource, admin, placeholder, columns, filters, filterControl, fields, toValues,
}: {
  title: string
  name: string
  resource: 'items' | 'partners'
  admin: boolean
  placeholder: string
  columns: TableColumnsType<T>
  filters?: object
  filterControl?: (resetPage: () => void) => React.ReactNode
  fields: React.ReactNode
  toValues: (row: T) => Values
}) {
  const [keyword, setKeyword] = useState('')
  const [editing, setEditing] = useState<T | null>()
  const [form] = Form.useForm<Values>()
  const client = useQueryClient()
  const { query, resetPage, pagination } = usePage<T>(resource, { keyword, ...filters })
  const refresh = () => {
    void client.invalidateQueries({ queryKey: [resource] })
    void client.invalidateQueries({ queryKey: ['dashboard'] })
  }
  const save = useMutation({
    mutationFn: ({ row, values }: { row: T | null; values: Values }) => row
      ? api.put(`/${resource}/${row.id}`, values)
      : api.post(`/${resource}`, values),
    onSuccess: () => {
      setEditing(undefined)
      refresh()
    },
  })
  const remove = useMutation({
    mutationFn: (id: number) => api.delete(`/${resource}/${id}`),
    onSuccess: refresh,
  })

  const tableColumns = admin ? [...columns, {
    title: '작업', key: 'actions', width: 132,
    render: (_: unknown, row: T) => <Space size={2}>
      <Button type="link" onClick={() => setEditing(row)}>수정</Button>
      <Popconfirm title={`${name}을(를) 삭제하시겠습니까?`} okText="삭제" cancelText="취소" onConfirm={() => remove.mutateAsync(row.id).catch(() => undefined)}>
        <Button type="link" danger disabled={remove.isPending}>삭제</Button>
      </Popconfirm>
    </Space>,
  }] : columns

  return <>
    <Heading title={title} action={admin && <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing(null)}>{name} 등록</Button>} />
    <Card>
      <Space wrap className="filters">
        <Search placeholder={placeholder} onSearch={(next) => { setKeyword(next); resetPage() }} />
        {filterControl?.(resetPage)}
      </Space>
      {query.isError ? <LoadError retry={() => void query.refetch()} /> :
        <Table rowKey="id" columns={tableColumns} dataSource={query.data?.content} loading={query.isFetching} pagination={pagination} scroll={{ x: 'max-content' }} />}
    </Card>
    {admin && editing !== undefined && <Modal
      open
      title={`${name} ${editing ? '수정' : '등록'}`}
      onCancel={() => setEditing(undefined)}
      closable={!save.isPending}
      maskClosable={!save.isPending}
      keyboard={!save.isPending}
      cancelButtonProps={{ disabled: save.isPending }}
      onOk={() => form.submit()}
      okText="저장"
      cancelText="취소"
      confirmLoading={save.isPending}
    >
      <Form<Values> form={form} layout="vertical" preserve={false} initialValues={editing ? toValues(editing) : undefined}
        onFinish={(values) => { if (!save.isPending) save.mutate({ row: editing, values }) }}>
        {fields}
      </Form>
    </Modal>}
  </>
}

const required = [{ required: true, whitespace: true }]
const itemColumns: TableColumnsType<Item> = [
  { title: '코드', dataIndex: 'code' },
  { title: '품목명', dataIndex: 'name' },
  { title: '단위', dataIndex: 'unit' },
  { title: '단가', dataIndex: 'unitPrice', align: 'right', render: currency },
  { title: '안전재고', dataIndex: 'safetyStock', align: 'right' },
  { title: '현재고', dataIndex: 'currentStock', align: 'right', render: (stock: number, row) => stock < row.safetyStock ? <Tag color="orange">{stock}</Tag> : stock },
]

export function Items({ admin }: { admin: boolean }) {
  return <MasterTable<Item, ItemRequest> title="품목 관리" name="품목" resource="items" admin={admin}
    placeholder="품목 코드 또는 이름 검색" columns={itemColumns}
    toValues={({ code, name, unit, unitPrice, safetyStock }) => ({ code, name, unit, unitPrice, safetyStock })}
    fields={<>
      <Form.Item label="코드" name="code" rules={required}><Input /></Form.Item>
      <Form.Item label="품목명" name="name" rules={required}><Input /></Form.Item>
      <Form.Item label="단위" name="unit" rules={required}><Input /></Form.Item>
      <Form.Item label="단가 (원)" name="unitPrice" rules={[{ required: true }]}><InputNumber min={0} precision={0} /></Form.Item>
      <Form.Item label="안전재고" name="safetyStock" rules={[{ required: true }]}><InputNumber min={0} precision={0} /></Form.Item>
    </>}
  />
}

const partnerColumns: TableColumnsType<Partner> = [
  { title: '거래처명', dataIndex: 'name' },
  { title: '유형', dataIndex: 'type', render: (type: PartnerType) => <Tag color={type === 'CUSTOMER' ? 'blue' : 'cyan'}>{partnerLabels[type]}</Tag> },
  { title: '사업자등록번호', dataIndex: 'businessNo' },
  { title: '담당자', dataIndex: 'contact' },
  { title: '전화번호', dataIndex: 'phone' },
  { title: '이메일', dataIndex: 'email' },
]

export function Partners({ admin }: { admin: boolean }) {
  const [type, setType] = useState<PartnerType>()
  return <MasterTable<Partner, PartnerRequest> title="거래처 관리" name="거래처" resource="partners" admin={admin}
    placeholder="거래처 검색" columns={partnerColumns} filters={{ type }}
    filterControl={(reset) => <Select<PartnerType> className="filter-select" placeholder="거래처 유형" allowClear options={options(partnerLabels)} value={type}
      onChange={(value) => { setType(value); reset() }} />}
    toValues={({ name, type, businessNo, contact, phone, email }) => ({ name, type, businessNo, contact, phone, email })}
    fields={<>
      <Form.Item label="거래처명" name="name" rules={required}><Input /></Form.Item>
      <Form.Item label="유형" name="type" rules={[{ required: true }]}><Select options={options(partnerLabels)} /></Form.Item>
      <Form.Item label="사업자등록번호" name="businessNo" initialValue=""><Input /></Form.Item>
      <Form.Item label="담당자" name="contact" initialValue=""><Input /></Form.Item>
      <Form.Item label="전화번호" name="phone" initialValue=""><Input /></Form.Item>
      <Form.Item label="이메일" name="email" initialValue="" rules={[{ type: 'email' }]}><Input /></Form.Item>
    </>}
  />
}
