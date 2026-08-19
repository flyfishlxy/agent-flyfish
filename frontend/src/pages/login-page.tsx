import { useState } from "react"
import { Loader2 } from "lucide-react"
import logoIcon from "@/assets/icon/logo-flyfish.svg"

interface LoginPageProps {
  onLoginSuccess: (data: LoginResult) => void
}

export interface LoginResult {
  token: string
  userId: string
  userName: string
  roleCode: string
  orgName: string
}

type AuthTab = "login" | "register"

export function LoginPage({ onLoginSuccess }: LoginPageProps) {
  const [tab, setTab] = useState<AuthTab>("login")
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState("")

  // 登录表单
  const [loginUserId, setLoginUserId] = useState("")
  const [loginPassword, setLoginPassword] = useState("")

  // 注册表单
  const [regUserId, setRegUserId] = useState("")
  const [regUserName, setRegUserName] = useState("")
  const [regPassword, setRegPassword] = useState("")
  const [regConfirmPassword, setRegConfirmPassword] = useState("")

  const apiBase = import.meta.env.VITE_API_BASE_URL || "/agent-flyfish"

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault()
    setError("")
    if (!loginUserId.trim() || !loginPassword.trim()) {
      setError("请输入账号和密码")
      return
    }
    setLoading(true)
    try {
      const res = await fetch(`${apiBase}/api/v1/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ userId: loginUserId.trim(), password: loginPassword }),
      })
      const data = await res.json()
      if (data.success && data.data) {
        onLoginSuccess(data.data as LoginResult)
      } else {
        setError(data.message || "登录失败")
      }
    } catch {
      setError("网络错误，请稍后重试")
    } finally {
      setLoading(false)
    }
  }

  const handleRegister = async (e: React.FormEvent) => {
    e.preventDefault()
    setError("")
    if (!regUserId.trim() || !regPassword.trim()) {
      setError("请输入账号和密码")
      return
    }
    if (regPassword !== regConfirmPassword) {
      setError("两次密码输入不一致")
      return
    }
    if (regPassword.length < 4) {
      setError("密码长度至少4位")
      return
    }
    setLoading(true)
    try {
      const res = await fetch(`${apiBase}/api/v1/auth/register`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          userId: regUserId.trim(),
          userName: regUserName.trim() || regUserId.trim(),
          password: regPassword,
        }),
      })
      const data = await res.json()
      if (data.success && data.data) {
        onLoginSuccess(data.data as LoginResult)
      } else {
        setError(data.message || "注册失败")
      }
    } catch {
      setError("网络错误，请稍后重试")
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-svh items-center justify-center bg-gradient-to-br from-[#eef2f9] to-[#dfe6f0]">
      <div className="w-full max-w-md rounded-2xl bg-white px-10 py-12 shadow-xl">
        {/* Logo + 标题 */}
        <div className="mb-8 flex flex-col items-center gap-3">
          <img src={logoIcon} alt="Logo" className="size-12" />
          <h1 className="text-2xl font-semibold text-[#232833]">Flyfish</h1>
          <p className="text-sm text-[#748094]">AI 驱动的智能体应用平台</p>
        </div>

        {/* Tab 切换 */}
        <div className="mb-6 flex rounded-lg bg-[#f3f6fc] p-1">
          <button
            type="button"
            onClick={() => { setTab("login"); setError("") }}
            className={`flex-1 rounded-md py-2 text-sm font-medium transition-colors ${
              tab === "login"
                ? "bg-white text-[#232833] shadow-sm"
                : "text-[#748094] hover:text-[#232833]"
            }`}
          >
            登录
          </button>
          <button
            type="button"
            onClick={() => { setTab("register"); setError("") }}
            className={`flex-1 rounded-md py-2 text-sm font-medium transition-colors ${
              tab === "register"
                ? "bg-white text-[#232833] shadow-sm"
                : "text-[#748094] hover:text-[#232833]"
            }`}
          >
            注册
          </button>
        </div>

        {/* 错误提示 */}
        {error && (
          <div className="mb-4 rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-600">
            {error}
          </div>
        )}

        {/* 登录表单 */}
        {tab === "login" && (
          <form onSubmit={handleLogin} className="flex flex-col gap-4">
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">账号</label>
              <input
                type="text"
                value={loginUserId}
                onChange={(e) => setLoginUserId(e.target.value)}
                placeholder="请输入账号"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
                autoComplete="username"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">密码</label>
              <input
                type="password"
                value={loginPassword}
                onChange={(e) => setLoginPassword(e.target.value)}
                placeholder="请输入密码"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
                autoComplete="current-password"
              />
            </div>
            <button
              type="submit"
              disabled={loading}
              className="mt-2 flex h-11 w-full items-center justify-center rounded-lg bg-[#3e7fee] text-sm font-medium text-white transition-colors hover:bg-[#2d6de6] disabled:opacity-60"
            >
              {loading ? <Loader2 className="size-5 animate-spin" /> : "登录"}
            </button>
            <p className="text-center text-xs text-[#748094]">
              默认账号 admin / 请查看文档获取初始密码
            </p>
          </form>
        )}

        {/* 注册表单 */}
        {tab === "register" && (
          <form onSubmit={handleRegister} className="flex flex-col gap-4">
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">账号</label>
              <input
                type="text"
                value={regUserId}
                onChange={(e) => setRegUserId(e.target.value)}
                placeholder="请输入账号"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
                autoComplete="username"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">姓名</label>
              <input
                type="text"
                value={regUserName}
                onChange={(e) => setRegUserName(e.target.value)}
                placeholder="请输入姓名（可选）"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">密码</label>
              <input
                type="password"
                value={regPassword}
                onChange={(e) => setRegPassword(e.target.value)}
                placeholder="请输入密码（至少4位）"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
                autoComplete="new-password"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-sm font-medium text-[#232833]">确认密码</label>
              <input
                type="password"
                value={regConfirmPassword}
                onChange={(e) => setRegConfirmPassword(e.target.value)}
                placeholder="请再次输入密码"
                className="w-full rounded-lg border border-[#d5dae7] px-4 py-2.5 text-sm text-[#232833] placeholder:text-[#a0a8b8] focus:border-[#3e7fee] focus:outline-none focus:ring-2 focus:ring-[#3e7fee]/20"
                autoComplete="new-password"
              />
            </div>
            <button
              type="submit"
              disabled={loading}
              className="mt-2 flex h-11 w-full items-center justify-center rounded-lg bg-[#3e7fee] text-sm font-medium text-white transition-colors hover:bg-[#2d6de6] disabled:opacity-60"
            >
              {loading ? <Loader2 className="size-5 animate-spin" /> : "注册"}
            </button>
          </form>
        )}
      </div>
    </div>
  )
}
