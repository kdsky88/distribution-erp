import { Descriptions, Drawer } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { get } from '../../api/client'
import { DetailState } from '../../components/common'

import { configs, activeTag } from './masterConfig'
import type { Master, MasterPath, MasterRow } from './masterConfig'
export function MasterDetail({
  path,
  id,
  close,
}: {
  path: MasterPath
  id: string
  close: () => void
}) {
  const query = useQuery({
    queryKey: [path, 'detail', Number(id)],
    queryFn: ({ signal }) => get<Master>(`${path}/${id}`, undefined, signal),
  })
  const row = query.data as MasterRow | undefined
  return (
    <Drawer open title={`${configs[path].name} 상세`} onClose={close} width={490}>
      {row ? (
        <Descriptions
          column={1}
          items={[
            ...configs[path].columns,
            { title: '사용 여부', dataIndex: 'active', render: activeTag },
          ].flatMap((column) => {
            if (!('dataIndex' in column) || typeof column.dataIndex !== 'string') return []
            const value = row[column.dataIndex]
            return {
              key: column.dataIndex,
              label: String(column.title),
              children:
                value == null
                  ? '—'
                  : column.render
                    ? (column.render(value, row, 0) as React.ReactNode)
                    : String(value),
            }
          })}
        />
      ) : (
        <DetailState pending={query.isPending} retry={() => void query.refetch()} />
      )}
    </Drawer>
  )
}
