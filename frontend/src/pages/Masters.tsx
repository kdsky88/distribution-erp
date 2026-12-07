import { useState } from 'react'
import { Button, Descriptions, Drawer, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Switch, Tag } from 'antd'
import type { TableColumnsType } from 'antd'
import { PlusOutlined, WarningOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import { api, get, showFieldErrors } from '../api/client'
import type { Item, Partner, User, Warehouse } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ActiveFilter, DetailState, Filters, Heading, Keyword, ListTable, money, num, number, options, partners, required, requiredText, roles, useList } from '../components/common'

type Master = Item | Partner | Warehouse | User
type MasterRow = Record<string, unknown> & { id: number; active: boolean }
type MasterPath = '/items' | '/partners' | '/warehouses' | '/users'

const activeTag = (active: boolean) => <Tag color={active ? 'green' : 'default'}>{active ? '사용' : '비활성'}</Tag>
const configs: Record<MasterPath, { title: string; name: string; columns: TableColumnsType<MasterRow>; keys: string[] }> = {
  '/items': { title: '품목', name: '품목', keys: ['keyword', 'active'], columns: [
    { title: '코드', dataIndex: 'code' }, { title: '품목명', dataIndex: 'name' }, { title: '단위', dataIndex: 'unit' },
    { title: '매입가', dataIndex: 'purchasePrice', align: 'right', render: money },
    { title: '판매가', dataIndex: 'salesPrice', align: 'right', render: money },
    { title: '안전재고', dataIndex: 'safetyStock', align: 'right', render: number },
    { title: '현재고', dataIndex: 'totalStock', align: 'right', render: (value: number, row) => value < Number(row.safetyStock) ? <span className="negative"><WarningOutlined /> {number(value)}</span> : number(value) },
  ] },
  '/partners': { title: '거래처', name: '거래처', keys: ['keyword', 'type', 'active'], columns: [
    { title: '거래처명', dataIndex: 'name' }, { title: '유형', dataIndex: 'type', render: (value: keyof typeof partners) => partners[value] },
    { title: '사업자등록번호', dataIndex: 'businessNo' }, { title: '담당자', dataIndex: 'contactName' },
    { title: '전화번호', dataIndex: 'phone' }, { title: '이메일', dataIndex: 'email' },
  ] },
  '/warehouses': { title: '창고', name: '창고', keys: ['active'], columns: [
    { title: '코드', dataIndex: 'code' }, { title: '창고명', dataIndex: 'name' }, { title: '주소', dataIndex: 'address' },
  ] },
  '/users': { title: '사용자', name: '사용자', keys: ['keyword', 'role', 'active'], columns: [
    { title: '아이디', dataIndex: 'username' }, { title: '이름', dataIndex: 'name' },
    { title: '역할', dataIndex: 'role', render: (value: keyof typeof roles) => <Tag color="blue">{roles[value]}</Tag> },
  ] },
}

function MasterForm({ path, row, close }: { path: MasterPath; row: MasterRow | null; close: () => void }) {
  const [form] = Form.useForm<Record<string, unknown>>()
  const active = Form.useWatch('active', form)
  const client = useQueryClient()
  const { user } = useAuth()
  const self = path === '/users' && row?.id === user?.id
  const save = useMutation({
    mutationFn: (body: Record<string, unknown>) => row ? api.put(`${path}/${row.id}`, body) : api.post(path, body),
    onError: (error) => showFieldErrors(form, error),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: [path] })
      void client.invalidateQueries({ queryKey: ['/dashboard/summary'] })
      void client.invalidateQueries({ queryKey: ['/stocks'] })
      void client.invalidateQueries({ queryKey: ['/audit-logs'] })
      close()
    },
  })
  const submit = () => form.submit()
  return <Modal open title={`${configs[path].name} ${row ? '수정' : '등록'}`} onCancel={close} closable={!save.isPending}
    maskClosable={!save.isPending} keyboard={!save.isPending} footer={<Space>
      <Button onClick={close} disabled={save.isPending}>닫기</Button>
      {row?.active && active === false
        ? <Popconfirm title="비활성화하시겠습니까?" okText="비활성화" cancelText="취소" onConfirm={submit}><Button danger type="primary" loading={save.isPending}>저장</Button></Popconfirm>
        : <Button type="primary" loading={save.isPending} onClick={submit}>저장</Button>}
    </Space>}>
    <Form form={form} layout="vertical" initialValues={row ?? { active: true }} onFinish={(values) => {
      if (save.isPending) return
      const body = { ...values }
      if (row) delete body.code
      if (path === '/users') {
        if (row) delete body.username
        else delete body.active
        if (!body.password) delete body.password
      }
      save.mutate(body)
    }}>
      {(path === '/items' || path === '/warehouses') && <Form.Item label="코드" name="code" rules={requiredText}><Input readOnly={Boolean(row)} /></Form.Item>}
      {path === '/users' && <Form.Item label="아이디" name="username" rules={requiredText}><Input readOnly={Boolean(row)} autoComplete="off" /></Form.Item>}
      <Form.Item label={path === '/users' ? '이름' : `${configs[path].name}명`} name="name" rules={requiredText}><Input /></Form.Item>
      {path === '/items' && <>
        <Form.Item label="단위" name="unit" rules={requiredText}><Input /></Form.Item>
        <Form.Item label="표준 매입가 (원)" name="purchasePrice" rules={required}><InputNumber {...num} /></Form.Item>
        <Form.Item label="표준 판매가 (원)" name="salesPrice" rules={required}><InputNumber {...num} /></Form.Item>
        <Form.Item label="안전재고" name="safetyStock" rules={required}><InputNumber {...num} /></Form.Item>
      </>}
      {path === '/partners' && <>
        <Form.Item label="유형" name="type" rules={required}><Select options={options(partners)} /></Form.Item>
        <Form.Item label="사업자등록번호" name="businessNo" rules={requiredText}><Input /></Form.Item>
        <Form.Item label="담당자" name="contactName"><Input /></Form.Item>
        <Form.Item label="전화번호" name="phone"><Input /></Form.Item>
        <Form.Item label="이메일" name="email" rules={[{ type: 'email' }]}><Input /></Form.Item>
      </>}
      {path === '/warehouses' && <Form.Item label="주소" name="address"><Input /></Form.Item>}
      {path === '/users' && <>
        <Form.Item label="역할" name="role" rules={required}><Select disabled={self} options={options(roles)} /></Form.Item>
        <Form.Item label={row ? '새 비밀번호 (변경 시 입력)' : '비밀번호'} name="password" rules={row ? [] : requiredText}><Input.Password autoComplete="new-password" /></Form.Item>
      </>}
      {(path !== '/users' || row) && <Form.Item label="사용 여부" name="active" valuePropName="checked"><Switch disabled={self} /></Form.Item>}
    </Form>
  </Modal>
}

function MasterDetail({ path, id, close }: { path: MasterPath; id: string; close: () => void }) {
  const query = useQuery({ queryKey: [path, 'detail', Number(id)], queryFn: ({ signal }) => get<Master>(`${path}/${id}`, undefined, signal) })
  const row = query.data as MasterRow | undefined
  return <Drawer open title={`${configs[path].name} 상세`} onClose={close} width={490}>
    {row ? <Descriptions column={1} items={[...configs[path].columns, { title: '사용 여부', dataIndex: 'active', render: activeTag }].flatMap((column) => {
      if (!('dataIndex' in column) || typeof column.dataIndex !== 'string') return []
      const value = row[column.dataIndex]
      return { key: column.dataIndex, label: String(column.title), children: value == null ? '—' : column.render ? column.render(value, row, 0) as React.ReactNode : String(value) }
    })} /> : <DetailState pending={query.isPending} retry={() => void query.refetch()} />}
  </Drawer>
}

export function MasterPage({ path }: { path: MasterPath }) {
  const config = configs[path]
  const admin = useAuth().user?.role === 'ADMIN'
  const list = useList<MasterRow>(path, { array: path === '/warehouses', filterKeys: config.keys })
  const [editing, setEditing] = useState<MasterRow | null>()
  const [search, setSearch] = useSearchParams()
  const record = search.get('record')
  return <>
    <Heading title={config.title} action={admin && <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing(null)}>{config.name} 등록</Button>} />
    <ListTable list={list} table={{ rowKey: 'id', rowClassName: (row) => row.active ? '' : 'inactive-row', columns: [
      ...config.columns, { title: '사용', dataIndex: 'active', render: activeTag },
      ...(admin ? [{ title: '작업', key: 'action', render: (_: unknown, row: MasterRow) => <Button type="link" onClick={() => setEditing(row)}>수정</Button> }] : []),
    ] }}>
      <Filters values={list.filters} submit={list.searchFilters}>
        {path !== '/warehouses' && <Keyword />}
        {path === '/partners' && <Form.Item name="type"><Select className="filter-select" placeholder="거래처 유형" allowClear options={options(partners)} /></Form.Item>}
        {path === '/users' && <Form.Item name="role"><Select className="filter-select" placeholder="역할" allowClear options={options(roles)} /></Form.Item>}
        <ActiveFilter />
      </Filters>
    </ListTable>
    {editing !== undefined && <MasterForm path={path} row={editing} close={() => setEditing(undefined)} />}
    {record && <MasterDetail path={path} id={record} close={() => { const next = new URLSearchParams(search); next.delete('record'); setSearch(next) }} />}
  </>
}
