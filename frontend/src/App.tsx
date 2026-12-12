import { DashboardPage } from './pages/dashboard/DashboardPage'
import { ItemsPage } from './pages/master/ItemsPage'
import { PartnersPage } from './pages/master/PartnersPage'
import { WarehousesPage } from './pages/master/WarehousesPage'
import { PurchaseOrderListPage } from './pages/purchase/PurchaseOrderListPage'
import { PurchaseOrderFormPage } from './pages/purchase/PurchaseOrderFormPage'
import { PurchaseOrderDetailPage } from './pages/purchase/PurchaseOrderDetailPage'
import { SalesOrderListPage } from './pages/sales/SalesOrderListPage'
import { SalesOrderFormPage } from './pages/sales/SalesOrderFormPage'
import { SalesOrderDetailPage } from './pages/sales/SalesOrderDetailPage'
import { ReceiptsPage } from './pages/purchase/ReceiptsPage'
import { ShipmentsPage } from './pages/sales/ShipmentsPage'
import { PurchaseReturnsPage } from './pages/purchase/PurchaseReturnsPage'
import { SalesReturnsPage } from './pages/sales/SalesReturnsPage'
import { StocksPage } from './pages/inventory/StocksPage'
import { LedgerPage } from './pages/inventory/LedgerPage'
import { StockTransfersPage } from './pages/inventory/StockTransfersPage'
import { StockAdjustmentsPage } from './pages/inventory/StockAdjustmentsPage'
import { UsersPage } from './pages/system/UsersPage'
import { AuditLogsPage } from './pages/system/AuditLogsPage'
import { useEffect } from 'react'
import { App as AntApp, Result } from 'antd'
import { Link, Route, Routes } from 'react-router-dom'
import { apiErrors } from './api/client'
import { AuthProvider } from './auth/AuthContext'
import { RequireRole } from './auth/RequireRole'
import { Shell } from './components/Shell'
import { LoginPage } from './pages/auth/LoginPage'

function ApiMessages() {
  const { message } = AntApp.useApp()
  useEffect(() => {
    const receive = (event: Event) =>
      void message.error((event as CustomEvent<{ message: string }>).detail.message)
    apiErrors.addEventListener('error', receive)
    return () => apiErrors.removeEventListener('error', receive)
  }, [message])
  return null
}

export function App() {
  return (
    <AuthProvider>
      <ApiMessages />
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route element={<RequireRole />}>
          <Route element={<Shell />}>
            <Route index element={<DashboardPage />} />
            <Route path="items" element={<ItemsPage key="items" />} />
            <Route path="partners" element={<PartnersPage key="partners" />} />
            <Route path="warehouses" element={<WarehousesPage key="warehouses" />} />
            <Route path="purchase-orders">
              <Route index element={<PurchaseOrderListPage key="purchase" />} />
              <Route path=":id" element={<PurchaseOrderDetailPage key="purchase" />} />
              <Route element={<RequireRole permission="purchaseOrder.write" />}>
                <Route path="new" element={<PurchaseOrderFormPage key="purchase-new" />} />
                <Route path=":id/edit" element={<PurchaseOrderFormPage key="purchase-edit" />} />
              </Route>
            </Route>
            <Route path="sales-orders">
              <Route index element={<SalesOrderListPage key="sales" />} />
              <Route path=":id" element={<SalesOrderDetailPage key="sales" />} />
              <Route element={<RequireRole permission="salesOrder.write" />}>
                <Route path="new" element={<SalesOrderFormPage key="sales-new" />} />
                <Route path=":id/edit" element={<SalesOrderFormPage key="sales-edit" />} />
              </Route>
            </Route>
            <Route path="goods-receipts" element={<ReceiptsPage key="receipts" />} />
            <Route path="shipments" element={<ShipmentsPage key="shipments" />} />
            <Route path="purchase-returns" element={<PurchaseReturnsPage key="purchase" />} />
            <Route path="sales-returns" element={<SalesReturnsPage key="sales" />} />
            <Route path="stocks" element={<StocksPage />} />
            <Route path="stock-ledger" element={<LedgerPage />} />
            <Route path="stock-transfers" element={<StockTransfersPage key="transfers" />} />
            <Route path="stock-adjustments" element={<StockAdjustmentsPage key="adjustments" />} />
            <Route element={<RequireRole permission="user.read" />}>
              <Route path="users" element={<UsersPage key="users" />} />
            </Route>
            <Route element={<RequireRole permission="auditLog.read" />}>
              <Route path="audit-logs" element={<AuditLogsPage />} />
            </Route>
            <Route
              path="*"
              element={
                <Result
                  status="404"
                  title="페이지를 찾을 수 없습니다"
                  extra={<Link to="/">대시보드로 돌아가기</Link>}
                />
              }
            />
          </Route>
        </Route>
      </Routes>
    </AuthProvider>
  )
}
