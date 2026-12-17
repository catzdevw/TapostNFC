import { Route, Routes } from 'react-router-dom'
import { SiteLayout } from './components/SiteLayout'
import { FAQPage, HomePage, HowItWorksPage, PolicyPage, ProductsPage, SupportPage } from './pages/PublicPages'
import { OrderPage } from './pages/OrderPage'
import { OperationsDashboard, AdminOrdersPage, AdminOrderDetailPage, AdminInventoryPage, CustomerOrdersPage, OrderClaimLandingPage } from './pages/CommercePages'
import { AdminCardsPage, MyCardsPage, ActivatePage } from './pages/CardPages'
import { ProfileEditor, ProfilePreviewPage, PublicProfilePage } from './pages/ProfilePages'
import { RegisterPage, LoginPage, VerifyEmailPage, ForgotPasswordPage,
  ResetPasswordPage, ProtectedRoute, CustomerDashboard } from './pages/AccountPages'

function ComingSoon({subject}: {subject:string}) {
  return <SiteLayout><div className="container-pad py-24"><p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Reserved for a future phase</p>
    <h1 className="mt-5 text-4xl font-semibold tracking-tight">{subject}</h1>
    <p className="mt-5 max-w-xl text-sm leading-8 text-neutral-600">This feature is reserved for future StraightUp development.</p>
  </div></SiteLayout>
}
export default function App() {
  return <Routes>
    <Route path="/" element={<HomePage/>}/>
    <Route path="/products" element={<ProductsPage/>}/>
    <Route path="/how-it-works" element={<HowItWorksPage/>}/>
    <Route path="/faq" element={<FAQPage/>}/>
    <Route path="/support" element={<SupportPage/>}/>
    <Route path="/privacy" element={<PolicyPage kind="privacy"/>}/>
    <Route path="/terms" element={<PolicyPage kind="terms"/>}/>
    <Route path="/order" element={<OrderPage/>}/>
    <Route path="/claim-order" element={<OrderClaimLandingPage/>}/>
    <Route path="/register" element={<RegisterPage/>}/>
    <Route path="/login" element={<LoginPage/>}/>
    <Route path="/admin/login" element={<LoginPage admin/>}/>
    <Route path="/verify-email" element={<VerifyEmailPage/>}/>
    <Route path="/forgot-password" element={<ForgotPasswordPage/>}/>
    <Route path="/reset-password" element={<ResetPasswordPage/>}/>
    <Route path="/dashboard" element={<ProtectedRoute role="CUSTOMER"><CustomerDashboard/></ProtectedRoute>}/>
    <Route path="/dashboard/profile" element={<ProtectedRoute role="CUSTOMER"><ProfileEditor/></ProtectedRoute>}/>
    <Route path="/dashboard/profile/preview" element={<ProtectedRoute role="CUSTOMER"><ProfilePreviewPage/></ProtectedRoute>}/>
    <Route path="/p/:slug" element={<PublicProfilePage/>}/>
    <Route path="/dashboard/cards" element={<ProtectedRoute role="CUSTOMER"><MyCardsPage/></ProtectedRoute>}/>
    <Route path="/admin" element={<ProtectedRoute role="ADMIN"><OperationsDashboard/></ProtectedRoute>}/>
    <Route path="/admin/orders" element={<ProtectedRoute role="ADMIN"><AdminOrdersPage/></ProtectedRoute>}/>
    <Route path="/admin/orders/:id" element={<ProtectedRoute role="ADMIN"><AdminOrderDetailPage/></ProtectedRoute>}/>
    <Route path="/admin/inventory" element={<ProtectedRoute role="ADMIN"><AdminInventoryPage/></ProtectedRoute>}/>
    <Route path="/dashboard/orders" element={<ProtectedRoute role="CUSTOMER"><CustomerOrdersPage/></ProtectedRoute>}/>
    <Route path="/admin/cards" element={<ProtectedRoute role="ADMIN"><AdminCardsPage/></ProtectedRoute>}/>
    <Route path="/activate" element={<ActivatePage/>}/>
    <Route path="/admin/*" element={<ProtectedRoute role="ADMIN"><ComingSoon subject="Admin operations"/></ProtectedRoute>}/>
    <Route path="*" element={<SiteLayout><div className="container-pad py-24"><h1 className="text-5xl font-bold">Page not found</h1><p className="mt-4 text-neutral-600">There’s no page at this URL.</p></div></SiteLayout>}/>
  </Routes>
}
