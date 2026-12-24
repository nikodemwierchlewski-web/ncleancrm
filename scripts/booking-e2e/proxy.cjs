const http=require('node:http'),fs=require('node:fs')
http.createServer((q,s)=>{
// Arkusze budowane z SCSS. Program uruchomiony z klas testowych ich nie ma.
const css=/^\/css\/[\w-]+\.css$/.test(q.url)&&process.env.TEST_CSS+q.url.slice(4)
if(css&&fs.existsSync(css)){s.setHeader('content-type','text/css');return fs.createReadStream(css).pipe(s)}
const req=http.request({hostname:'127.0.0.1',port:q.url.startsWith('/crm/')?19002:19003,path:q.url,method:q.method,headers:q.headers},res=>{
s.writeHead(res.statusCode,res.headers);res.pipe(s)})
req.on('error',()=>{s.writeHead(502);s.end()});q.pipe(req)
}).listen(19004,'127.0.0.1')
