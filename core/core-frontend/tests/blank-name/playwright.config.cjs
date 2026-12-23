module.exports = {
  testDir: __dirname,
  testMatch: 'browser.cjs',
  workers: 1,
  timeout: 60000,
  reporter: 'dot',
  outputDir: '/tmp/dataease-blank-name-results',
  use: { channel: 'chrome', viewport: { width: 1200, height: 1000 }, trace: 'retain-on-failure' }
}
