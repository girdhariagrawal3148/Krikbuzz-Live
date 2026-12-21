const CACHE = 'krikbuzz-shell-v1'
self.addEventListener('install',event=>{
  event.waitUntil((async()=>{
    const cache=await caches.open(CACHE)
    const index=await fetch('/')
    const html=await index.clone().text()
    await cache.addAll(['/ball.svg','/stadium.png','/manifest.webmanifest',
      ...Array.from(html.matchAll(/(?:href|src)="(\/assets\/[^"]+)"/g),m=>m[1])])
    await cache.put('/',index)
    await self.skipWaiting()
  })())
})
self.addEventListener('activate',event=>event.waitUntil(self.clients.claim()))
self.addEventListener('fetch',event=>{
  const url=new URL(event.request.url)
  if(event.request.method!=='GET'||url.origin!==location.origin||url.pathname.startsWith('/api/'))return
  event.respondWith((async()=>{
    const cache=await caches.open(CACHE)
    try{
      const response=await fetch(event.request)
      if(response.ok)await cache.put(event.request,response.clone())
      return response
    }catch{
      return (await cache.match(event.request)) || (event.request.mode==='navigate' && await cache.match('/')) || Response.error()
    }
  })())
})

