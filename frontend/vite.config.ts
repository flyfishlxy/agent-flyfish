import path from "path"
import tailwindcss from "@tailwindcss/vite"
import react from "@vitejs/plugin-react"
import { defineConfig } from "vitest/config"

// https://vite.dev/config/
export default defineConfig({
  base: "/agent-flyfish/",
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      "@": path.resolve(__dirname, "./src"),
    },
  },
  build: {
    outDir: path.resolve(__dirname, "../backend/web/src/main/resources/static"),
    emptyOutDir: true,
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            // React 核心
            { name: "react-vendor", test: /node_modules[\\/]react(-dom)?\//, priority: 20 },
            // React 生态
            { name: "react-router", test: /node_modules[\\/]react-router\//, priority: 15 },
            { name: "react-query", test: /node_modules[\\/]@tanstack[\\/]react-query\//, priority: 15 },
            // UI 基础
            { name: "radix-ui", test: /node_modules[\\/]radix-ui\//, priority: 12 },
            { name: "lucide-icons", test: /node_modules[\\/]lucide-react\//, priority: 12 },
            // Markdown 渲染
            { name: "markdown", test: /node_modules[\\/](react-markdown|remark-gfm|unified|bail|extend|unist|remark|rehype|vfile)\//, priority: 12 },
            // 日期库
            { name: "date-libs", test: /node_modules[\\/](date-fns|dayjs)\//, priority: 10 },
            // 其他 node_modules 兜底
            { name: "vendor", test: /node_modules\//, priority: 5, minSize: 10000 },
          ],
        },
      },
    },
  },
  test: {
    environment: "jsdom",
    setupFiles: ["./src/test/setup.ts"],
  },
})
