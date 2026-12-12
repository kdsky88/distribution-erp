import { Tag } from 'antd'
import type { TableColumnsType } from 'antd'
import { WarningOutlined } from '@ant-design/icons'
import type { Item, Partner, User, Warehouse } from '../../api/types'
import { money, number, partners, roles } from '../../components/common'

export type Master = Item | Partner | Warehouse | User
export type MasterRow = Record<string, unknown> & { id: number; active: boolean }
export type MasterPath = '/items' | '/partners' | '/warehouses' | '/users'

export const masterWritePermission = {
  '/items': 'item.write',
  '/partners': 'partner.write',
  '/warehouses': 'warehouse.write',
  '/users': 'user.write',
} as const

export const activeTag = (active: boolean) => (
  <Tag color={active ? 'green' : 'default'}>{active ? '사용' : '비활성'}</Tag>
)
export const configs: Record<
  MasterPath,
  { title: string; name: string; columns: TableColumnsType<MasterRow>; keys: string[] }
> = {
  '/items': {
    title: '품목',
    name: '품목',
    keys: ['keyword', 'active'],
    columns: [
      { title: '코드', dataIndex: 'code' },
      { title: '품목명', dataIndex: 'name' },
      { title: '단위', dataIndex: 'unit' },
      { title: '매입가', dataIndex: 'purchasePrice', align: 'right', render: money },
      { title: '판매가', dataIndex: 'salesPrice', align: 'right', render: money },
      { title: '안전재고', dataIndex: 'safetyStock', align: 'right', render: number },
      {
        title: '현재고',
        dataIndex: 'totalStock',
        align: 'right',
        render: (value: number, row) =>
          value < Number(row.safetyStock) ? (
            <span className="negative">
              <WarningOutlined /> {number(value)}
            </span>
          ) : (
            number(value)
          ),
      },
    ],
  },
  '/partners': {
    title: '거래처',
    name: '거래처',
    keys: ['keyword', 'type', 'active'],
    columns: [
      { title: '거래처명', dataIndex: 'name' },
      {
        title: '유형',
        dataIndex: 'type',
        render: (value: keyof typeof partners) => partners[value],
      },
      { title: '사업자등록번호', dataIndex: 'businessNo' },
      { title: '담당자', dataIndex: 'contactName' },
      { title: '전화번호', dataIndex: 'phone' },
      { title: '이메일', dataIndex: 'email' },
    ],
  },
  '/warehouses': {
    title: '창고',
    name: '창고',
    keys: ['active'],
    columns: [
      { title: '코드', dataIndex: 'code' },
      { title: '창고명', dataIndex: 'name' },
      { title: '주소', dataIndex: 'address' },
    ],
  },
  '/users': {
    title: '사용자',
    name: '사용자',
    keys: ['keyword', 'role', 'active'],
    columns: [
      { title: '아이디', dataIndex: 'username' },
      { title: '이름', dataIndex: 'name' },
      {
        title: '역할',
        dataIndex: 'role',
        render: (value: keyof typeof roles) => <Tag color="blue">{roles[value]}</Tag>,
      },
    ],
  },
}
