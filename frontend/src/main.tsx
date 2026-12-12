import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { App as AntApp, ConfigProvider } from 'antd'
import koKR from 'antd/locale/ko_KR'
import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from './App'
import { notifyError } from './api/client'
import 'antd/dist/reset.css'
import './styles.css'
import 'dayjs/locale/ko'
import dayjs from 'dayjs'

dayjs.locale('ko')

const client: QueryClient = new QueryClient({
  queryCache: new QueryCache({ onError: (error) => notifyError(error, client) }),
  mutationCache: new MutationCache({ onError: (error) => notifyError(error, client) }),
  defaultOptions: { queries: { retry: false, staleTime: 15_000 } },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ConfigProvider
      locale={koKR}
      theme={{
        token: {
          colorPrimary: '#214fc6',
          borderRadius: 9,
          fontFamily: 'Inter, Pretendard, system-ui, sans-serif',
        },
        components: {
          Layout: { siderBg: '#142344' },
          Menu: { darkItemBg: '#142344', darkItemSelectedBg: '#2854bf' },
        },
      }}
    >
      <AntApp>
        <QueryClientProvider client={client}>
          <BrowserRouter>
            <App />
          </BrowserRouter>
        </QueryClientProvider>
      </AntApp>
    </ConfigProvider>
  </StrictMode>,
)
