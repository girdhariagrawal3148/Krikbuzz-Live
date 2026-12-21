import {createHash} from 'node:crypto'
import {createWriteStream} from 'node:fs'
import {mkdir,rename} from 'node:fs/promises'
import {pipeline} from 'node:stream/promises'
const url='https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf'
const sha=createHash('sha256')
await mkdir('.local',{recursive:true})
const result=await fetch(url)
if(!result.ok)throw new Error('Model download failed '+result.status)
await pipeline(result.body,async function*(data){
  for await(const chunk of data){sha.update(chunk);yield chunk}
},createWriteStream('.local/qwen.part'))
if(sha.digest('hex')!=='74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db')throw Error('Unexpected model checksum')
await rename('.local/qwen.part','.local/qwen.gguf')
console.log('Local model installed')
