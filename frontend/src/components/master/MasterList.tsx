import { useState } from 'react'
import { Button, Form, Select } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useSearchParams } from 'react-router-dom'
import { useCan } from '../../auth/permissions'
import { Heading, options, partners, roles } from '../../components/common'
import { ActiveFilter, Filters, Keyword, ListTable, useList } from '../../components/list'

import { configs, activeTag, masterWritePermission } from './masterConfig'
import type { MasterPath, MasterRow } from './masterConfig'
import { MasterForm } from './MasterForm'
import { MasterDetail } from './MasterDetail'
export function MasterPage({ path }: { path: MasterPath }) {
  const config = configs[path]
  const canWrite = useCan(masterWritePermission[path])
  const list = useList<MasterRow>(path, { array: path === '/warehouses', filterKeys: config.keys })
  const [editing, setEditing] = useState<MasterRow | null>()
  const [search, setSearch] = useSearchParams()
  const record = search.get('record')
  return (
    <>
      <Heading
        title={config.title}
        action={
          canWrite && (
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing(null)}>
              {config.name} 등록
            </Button>
          )
        }
      />
      <ListTable
        list={list}
        table={{
          rowKey: 'id',
          rowClassName: (row) => (row.active ? '' : 'inactive-row'),
          columns: [
            ...config.columns,
            { title: '사용', dataIndex: 'active', render: activeTag },
            ...(canWrite
              ? [
                  {
                    title: '작업',
                    key: 'action',
                    render: (_: unknown, row: MasterRow) => (
                      <Button type="link" onClick={() => setEditing(row)}>
                        수정
                      </Button>
                    ),
                  },
                ]
              : []),
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          {path !== '/warehouses' && <Keyword />}
          {path === '/partners' && (
            <Form.Item name="type">
              <Select
                className="filter-select"
                placeholder="거래처 유형"
                allowClear
                options={options(partners)}
              />
            </Form.Item>
          )}
          {path === '/users' && (
            <Form.Item name="role">
              <Select
                className="filter-select"
                placeholder="역할"
                allowClear
                options={options(roles)}
              />
            </Form.Item>
          )}
          <ActiveFilter />
        </Filters>
      </ListTable>
      {editing !== undefined && (
        <MasterForm path={path} row={editing} close={() => setEditing(undefined)} />
      )}
      {record && (
        <MasterDetail
          path={path}
          id={record}
          close={() => {
            const next = new URLSearchParams(search)
            next.delete('record')
            setSearch(next)
          }}
        />
      )}
    </>
  )
}
