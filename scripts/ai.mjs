import http from 'node:http'
import {getLlama, LlamaChatSession} from 'node-llama-cpp'

const llama = await getLlama({gpu:false, build:'never'})
const model = await llama.loadModel({modelPath: process.env.MODEL_PATH || '.local/qwen.gguf'})
const context = await model.createContext({contextSize:1024, threads:4})
const sequence = context.getSequence()
let tail = Promise.resolve()
async function infer({messages,temperature}) {
  await sequence.clearHistory()
  const chat = new LlamaChatSession({contextSequence:sequence, systemPrompt:messages[0].content})
  try {
    const content = await chat.prompt(messages[1].content,{maxTokens:4,temperature})
    return {choices:[{message:{content}}]}
  } finally { chat.dispose({disposeSequence:false}) }
}
http.createServer(async (req,res) => {
  if (req.method !== 'POST' || req.url !== '/v1/chat/completions') return res.writeHead(404).end()
  try {
    let body = ''
    for await (const chunk of req) {
      body += chunk
      if (body.length > 8192) return res.writeHead(413).end()
    }
    const data = JSON.parse(body)
    const work = tail.then(() => res.destroyed ? null : infer(data))
    tail = work.catch(()=>{})
    res.setHeader('content-type','application/json')
    res.end(JSON.stringify(await work))
  } catch (e) {
    console.error(e.message)
    res.writeHead(500).end()
  }
}).listen(8091,'127.0.0.1',()=>console.log('Local Qwen ready at 127.0.0.1:8091'))
