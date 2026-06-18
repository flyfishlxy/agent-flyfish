# Vite 前端模板

这是一个基于 Vite、React、TypeScript 和 shadcn/ui 的前端项目模板。项目已经内置路由、基础页面、常用 UI 组件、状态管理、表单校验、Markdown 展示、表格能力和基础测试配置，适合作为中后台、组件展示或业务前端的起始工程。

## 环境要求

- Node.js：`22.15.0`
- 包管理器：`npm`

建议使用 `nvm` 固定 Node 版本：

```bash
nvm install 22.15.0
source ~/.nvm/nvm.sh && nvm use 22.15.0
```

## 安装依赖

项目包含 `package-lock.json`，首次拉取后推荐使用 `npm ci` 安装依赖：

```bash
npm ci
```

如果只是本地日常开发并需要更新依赖锁文件，可以使用：

```bash
npm install
```

## 本地启动

进入项目根目录后执行：

```bash
source ~/.nvm/nvm.sh && nvm use 22.15.0 >/dev/null
npm run dev
```

Vite 默认会启动本地开发服务，通常访问：

```text
http://localhost:5173
```

## 常用命令

```bash
npm run dev
```

启动 Vite 开发服务器，支持热更新。

```bash
npm run build
```

执行 TypeScript 构建检查并生成生产构建产物。

```bash
npm run preview
```

本地预览生产构建结果。

```bash
npm run lint
```

运行 ESLint 检查。

```bash
npm test
```

运行 Vitest 单元测试。

## 主要技术栈

- 构建工具：Vite 8，使用 `@vitejs/plugin-react` 和 `@tailwindcss/vite`
- 语言与类型：TypeScript 6，React 19
- 路由：React Router 7，路由配置集中在 `src/router/`
- UI 体系：shadcn/ui，配置为 `radix-nova` 风格，基础组件位于 `src/components/ui/`
- 样式方案：Tailwind CSS v4，主题变量和全局样式维护在 `src/index.css`
- 图标：lucide-react
- 状态管理：zustand
- 表单与校验：react-hook-form、zod
- 请求与流式数据：axios、`@microsoft/fetch-event-source`
- 服务端状态：TanStack Query
- 认证与 Cookie：项目 OAuth 模块、js-cookie
- 表格：`@tanstack/react-table`
- 日期与日历：date-fns、dayjs、react-day-picker
- Markdown：react-markdown、remark-gfm
- 通知：sonner
- 测试与质量：Vitest、React Testing Library、`@testing-library/jest-dom`、`@testing-library/user-event`、jsdom、ESLint、typescript-eslint

## 项目结构

```text
src/
  App.tsx                 # 应用壳、顶层路由挂载和全局 Toaster
  main.tsx                # React 入口
  index.css               # Tailwind v4、主题变量和全局样式
  router/                 # path -> Component 路由配置
  pages/                  # 页面组件
  components/
    ui/                   # shadcn/ui 基础组件
    shared/               # 可复用业务组件
    layouts/              # 页面级布局组件
  constants/              # 路由、导航、展示项等静态配置
  store/                  # zustand store
  hooks/                  # 通用 hooks
  lib/                    # 工具函数与基础能力
```

## 当前页面

- `/`：首页与模板概览
- `/forms`：表单组件展示
- `/data`：数据展示组件示例
- `/feedback`：反馈类组件示例

## 开发约定

- 新增页面放入 `src/pages/`，并在 `src/router/app-routes.ts` 中注册路由。
- 路由 path、导航项和组件展示配置优先放到 `src/constants/`。
- 基础 UI 组件优先复用 `src/components/ui/` 中的 shadcn/ui 组件。
- 公共 className 合并使用 `@/lib/utils` 中的 `cn()`。
- 跨页面共享状态再放入 `src/store/`，单页面交互优先使用组件本地 state。
- 接口数据、缓存、重新拉取和 mutation 后失效刷新优先使用 TanStack Query。
- 修改 React、路由、样式或 UI 组件后，建议至少运行 `npm test`、`npm run lint` 和 `npm run build`。
