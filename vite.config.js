import {defineConfig} from 'vite'
export default defineConfig({
  build:{outDir:'target/classes/static',emptyOutDir:true},
  server:{proxy:{'/api':'http://127.0.0.1:8080','/ws':{target:'ws://127.0.0.1:8080',ws:true}}}
})
