import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    // cada arquivo sobe um banco PGlite em memória; vários ao mesmo tempo
    // derrubam os processos em máquinas com pouca memória
    fileParallelism: false,
  },
});
