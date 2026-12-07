import { useEffect, useState } from 'react'
import { Button, Input, Result, Select, Spin } from 'antd'
import { keepPreviousData, useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { get } from '../api/client'
import type { Item, MovementType, OrderStatus, Page, Partner, PartnerType } from '../api/types'

export const currency = (value: number) => `${value.toLocaleString('ko-KR')}원`
export const dateTime = (value: string) => value.replace('T', ' ').slice(0, 16)

export const partnerLabels: Record<PartnerType, string> = { CUSTOMER: '고객사', SUPPLIER: '공급사' }
export const movementLabels: Record<MovementType, string> = { IN: '입고', OUT: '출고', ADJUST: '조정' }
export const statusLabels: Record<OrderStatus, string> = { DRAFT: '초안', CONFIRMED: '확정', SHIPPED: '출고 완료', CANCELLED: '취소' }
export const statusColors: Record<OrderStatus, string> = { DRAFT: 'default', CONFIRMED: 'blue', SHIPPED: 'green', CANCELLED: 'red' }

export function options<T extends string>(labels: Record<T, string>) {
  return Object.entries(labels).map(([value, label]) => ({ value: value as T, label: label as string }))
}

export function usePage<T>(resource: string, filters: object) {
  const [page, setPage] = useState(0)
  const query = useQuery({
    queryKey: [resource, 'page', { ...filters, page }],
    queryFn: ({ signal }) => get<Page<T>>(`/${resource}`, { ...filters, page, size: 20 }, signal),
    placeholderData: keepPreviousData,
  })

  useEffect(() => {
    if (query.data && !query.isPlaceholderData && page >= query.data.totalPages) {
      setPage(Math.max(0, query.data.totalPages - 1))
    }
  }, [page, query.data, query.isPlaceholderData])

  return {
    query,
    resetPage: () => setPage(0),
    pagination: { current: page + 1, total: query.data?.totalElements ?? 0, pageSize: 20, showSizeChanger: false, onChange: (value: number) => setPage(value - 1) },
  }
}

export function Heading({ title, action }: { title: string; action?: React.ReactNode }) {
  return <div className="heading"><h1>{title}</h1>{action}</div>
}

export function Search({ placeholder, onSearch }: { placeholder: string; onSearch: (value: string) => void }) {
  return <Input.Search className="search" allowClear placeholder={placeholder} onChange={(event) => {
    if (event.target.value === '') onSearch('')
  }} onSearch={(value) => onSearch(value.trim())} />
}

export function LoadError({ retry }: { retry: () => void }) {
  return <Result status="error" title="데이터를 불러오지 못했습니다" extra={<Button onClick={retry}>다시 시도</Button>} />
}

function Lookup<T extends { id: number }>({ resource, getLabel, placeholder, value, onChange, allowClear, id }: {
  resource: string
  getLabel: (row: T) => string
  placeholder: string
  value?: number
  onChange?: (value?: number, row?: T) => void
  allowClear?: boolean
  id?: string
}) {
  const [search, setSearch] = useState('')
  const [keyword, setKeyword] = useState('')
  useEffect(() => {
    const timeout = window.setTimeout(() => setKeyword(search.trim()), 250)
    return () => window.clearTimeout(timeout)
  }, [search])

  const rows = useInfiniteQuery({
    queryKey: [resource, 'lookup', { keyword }],
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) => get<Page<T>>(`/${resource}`, { keyword, page: pageParam, size: 20 }, signal),
    getNextPageParam: (last) => last.page + 1 < last.totalPages ? last.page + 1 : undefined,
  })
  const available = rows.data?.pages.flatMap((page) => page.content) ?? []
  const selected = useQuery({
    queryKey: [resource, 'detail', value],
    queryFn: ({ signal }) => get<T>(`/${resource}/${value}`, undefined, signal),
    enabled: value !== undefined && !available.some((row) => row.id === value),
  })
  const choices = available.map((row) => ({ value: row.id, label: getLabel(row) }))

  return <Select<number>
    id={id}
    value={value}
    onChange={(next) => {
      setSearch('')
      onChange?.(next, available.find((row) => row.id === next) ?? (selected.data?.id === next ? selected.data : undefined))
    }}
    labelRender={(label) => label.label ?? (selected.data ? getLabel(selected.data) : String(label.value))}
    allowClear={allowClear}
    showSearch
    searchValue={search}
    onSearch={setSearch}
    filterOption={false}
    placeholder={placeholder}
    options={choices}
    notFoundContent={rows.isFetching ? <Spin size="small" /> : undefined}
    onPopupScroll={(event) => {
      const list = event.currentTarget
      if (list.scrollHeight - list.scrollTop - list.clientHeight < 48 && rows.hasNextPage && !rows.isFetching) {
        void rows.fetchNextPage()
      }
    }}
  />
}

export function ItemSelect(props: Pick<Parameters<typeof Lookup<Item>>[0], 'value' | 'onChange' | 'allowClear' | 'id'>) {
  return <Lookup<Item> {...props} resource="items" getLabel={(item) => `${item.code} · ${item.name}`} placeholder="품목 검색 및 선택" />
}

export function PartnerSelect(props: Pick<Parameters<typeof Lookup<Partner>>[0], 'value' | 'onChange' | 'id'>) {
  return <Lookup<Partner> {...props} resource="partners" getLabel={(partner) => partner.name} placeholder="거래처 검색 및 선택" />
}
