import { useEffect, useState } from 'react'
import { Select, Spin } from 'antd'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { get } from '../api/client'
import type { Item, Page, Partner, PartnerType, User, Warehouse } from '../api/types'

type SelectProps<T> = {
  value?: number
  onChange?: (value?: number, row?: T) => void
  allowClear?: boolean
  disabled?: boolean
  id?: string
  exclude?: number[]
}
type LookupProps<T> = SelectProps<T> & {
  path: string
  params?: object
  placeholder: string
  label: (row: T) => string
}

function Lookup<T extends { id: number }>({
  path,
  params,
  placeholder,
  label,
  value,
  exclude,
  onChange,
  ...props
}: LookupProps<T>) {
  const [search, setSearch] = useState('')
  const [keyword, setKeyword] = useState('')
  useEffect(() => {
    const timeout = window.setTimeout(() => setKeyword(search.trim()), 250)
    return () => window.clearTimeout(timeout)
  }, [search])
  const rows = useInfiniteQuery({
    queryKey: [path, 'lookup', params, keyword],
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) =>
      get<Page<T>>(path, { ...params, keyword, size: 20, page: pageParam }, signal),
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    enabled: !props.disabled,
  })
  const available = rows.data?.pages.flatMap((page) => page.content) ?? []
  const selected = useQuery({
    queryKey: [path, 'detail', value],
    queryFn: ({ signal }) => get<T>(`${path}/${value}`, undefined, signal),
    enabled: value !== undefined && !available.some((row) => row.id === value),
  })
  return (
    <Select<number>
      {...props}
      value={value}
      placeholder={placeholder}
      aria-label={placeholder}
      className="lookup"
      showSearch
      searchValue={search}
      onSearch={setSearch}
      filterOption={false}
      options={available.map((row) => ({
        value: row.id,
        label: label(row),
        disabled: exclude?.includes(row.id),
      }))}
      labelRender={(option) =>
        option.label ?? (selected.data ? label(selected.data) : String(option.value))
      }
      onChange={(next) => {
        setSearch('')
        onChange?.(
          next,
          available.find((row) => row.id === next),
        )
      }}
      notFoundContent={rows.isFetching ? <Spin size="small" /> : undefined}
      onPopupScroll={(event) => {
        const list = event.currentTarget
        if (
          list.scrollHeight - list.scrollTop - list.clientHeight < 48 &&
          rows.hasNextPage &&
          !rows.isFetching
        )
          void rows.fetchNextPage()
      }}
    />
  )
}

export function ItemSelect({ active = true, ...props }: SelectProps<Item> & { active?: boolean }) {
  return (
    <Lookup<Item>
      {...props}
      path="/items"
      params={active ? { active } : undefined}
      label={(item) => `${item.code} · ${item.name}`}
      placeholder="품목 검색"
    />
  )
}

export function PartnerSelect({
  type,
  active = true,
  ...props
}: SelectProps<Partner> & { type: PartnerType; active?: boolean }) {
  return (
    <Lookup<Partner>
      {...props}
      path="/partners"
      params={{ type, active: active || undefined }}
      label={(row) => row.name}
      placeholder={type === 'SUPPLIER' ? '공급사 검색' : '고객 검색'}
    />
  )
}

export function UserSelect(props: SelectProps<User>) {
  return (
    <Lookup<User>
      {...props}
      path="/users"
      label={(row) => `${row.name} · ${row.username}`}
      placeholder="사용자 검색"
    />
  )
}

export function useWarehouses(active?: boolean, enabled = true) {
  return useQuery({
    queryKey: ['/warehouses', 'lookup', active],
    queryFn: ({ signal }) => get<Warehouse[]>('/warehouses', { active }, signal),
    enabled,
  })
}

export function WarehouseSelect({
  value,
  onChange,
  exclude,
  retain,
  active = true,
  ...props
}: SelectProps<Warehouse> & { active?: boolean; retain?: number }) {
  const warehouses = useWarehouses(
    active && retain === undefined ? true : undefined,
    !props.disabled,
  )
  return (
    <Select<number>
      {...props}
      value={value}
      placeholder="창고 선택"
      aria-label="창고 선택"
      className="lookup"
      showSearch
      optionFilterProp="label"
      loading={warehouses.isFetching}
      options={warehouses.data
        ?.filter((row) => !active || row.active || row.id === retain)
        .map((row) => ({ value: row.id, label: row.name, disabled: exclude?.includes(row.id) }))}
      onChange={(next) =>
        onChange?.(
          next,
          warehouses.data?.find((row) => row.id === next),
        )
      }
    />
  )
}
