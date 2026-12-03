export default {
  server: {
    proxy: {
      // 导出容器按部署环境的 API 路径回调，开发模式也转发到同一后端。
      '/de2api/internal/spreadsheet-export/query': {
        target: 'http://localhost:8100',
        changeOrigin: true
      },
      '/api/f': {
        target: 'http://localhost:8100',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/api\/f/, '')
      },
      // 使用 proxy 实例
      '/api': {
        target: 'http://localhost:8100',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/api/, 'de2api')
      }
    },
    port: 7070
  }
}
