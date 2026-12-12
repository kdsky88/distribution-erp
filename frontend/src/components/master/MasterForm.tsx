import { Button, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Switch } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, showFieldErrors } from '../../api/client'
import { useAuth } from '../../auth/AuthContext'
import { num, options, partners, required, requiredText, roles } from '../../components/common'

import { configs } from './masterConfig'
import type { MasterPath, MasterRow } from './masterConfig'
export function MasterForm({
  path,
  row,
  close,
}: {
  path: MasterPath
  row: MasterRow | null
  close: () => void
}) {
  const [form] = Form.useForm<Record<string, unknown>>()
  const active = Form.useWatch('active', form)
  const client = useQueryClient()
  const { user } = useAuth()
  const self = path === '/users' && row?.id === user?.id
  const save = useMutation({
    mutationFn: (body: Record<string, unknown>) =>
      row ? api.put(`${path}/${row.id}`, body) : api.post(path, body),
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
  return (
    <Modal
      open
      title={`${configs[path].name} ${row ? '수정' : '등록'}`}
      onCancel={close}
      closable={!save.isPending}
      maskClosable={!save.isPending}
      keyboard={!save.isPending}
      footer={
        <Space>
          <Button onClick={close} disabled={save.isPending}>
            닫기
          </Button>
          {row?.active && active === false ? (
            <Popconfirm
              title="비활성화하시겠습니까?"
              okText="비활성화"
              cancelText="취소"
              onConfirm={submit}
            >
              <Button danger type="primary" loading={save.isPending}>
                저장
              </Button>
            </Popconfirm>
          ) : (
            <Button type="primary" loading={save.isPending} onClick={submit}>
              저장
            </Button>
          )}
        </Space>
      }
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={row ?? { active: true }}
        onFinish={(values) => {
          if (save.isPending) return
          const body = { ...values }
          if (row) delete body.code
          if (path === '/users') {
            if (row) delete body.username
            else delete body.active
            if (!body.password) delete body.password
          }
          save.mutate(body)
        }}
      >
        {(path === '/items' || path === '/warehouses') && (
          <Form.Item label="코드" name="code" rules={requiredText}>
            <Input readOnly={Boolean(row)} />
          </Form.Item>
        )}
        {path === '/users' && (
          <Form.Item label="아이디" name="username" rules={requiredText}>
            <Input readOnly={Boolean(row)} autoComplete="off" />
          </Form.Item>
        )}
        <Form.Item
          label={path === '/users' ? '이름' : `${configs[path].name}명`}
          name="name"
          rules={requiredText}
        >
          <Input />
        </Form.Item>
        {path === '/items' && (
          <>
            <Form.Item label="단위" name="unit" rules={requiredText}>
              <Input />
            </Form.Item>
            <Form.Item label="표준 매입가 (원)" name="purchasePrice" rules={required}>
              <InputNumber {...num} />
            </Form.Item>
            <Form.Item label="표준 판매가 (원)" name="salesPrice" rules={required}>
              <InputNumber {...num} />
            </Form.Item>
            <Form.Item label="안전재고" name="safetyStock" rules={required}>
              <InputNumber {...num} />
            </Form.Item>
          </>
        )}
        {path === '/partners' && (
          <>
            <Form.Item label="유형" name="type" rules={required}>
              <Select options={options(partners)} />
            </Form.Item>
            <Form.Item label="사업자등록번호" name="businessNo" rules={requiredText}>
              <Input />
            </Form.Item>
            <Form.Item label="담당자" name="contactName">
              <Input />
            </Form.Item>
            <Form.Item label="전화번호" name="phone">
              <Input />
            </Form.Item>
            <Form.Item label="이메일" name="email" rules={[{ type: 'email' }]}>
              <Input />
            </Form.Item>
          </>
        )}
        {path === '/warehouses' && (
          <Form.Item label="주소" name="address">
            <Input />
          </Form.Item>
        )}
        {path === '/users' && (
          <>
            <Form.Item label="역할" name="role" rules={required}>
              <Select disabled={self} options={options(roles)} />
            </Form.Item>
            <Form.Item
              label={row ? '새 비밀번호 (변경 시 입력)' : '비밀번호'}
              name="password"
              rules={row ? [] : requiredText}
            >
              <Input.Password autoComplete="new-password" />
            </Form.Item>
          </>
        )}
        {(path !== '/users' || row) && (
          <Form.Item label="사용 여부" name="active" valuePropName="checked">
            <Switch disabled={self} />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}
