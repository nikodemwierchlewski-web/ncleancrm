const http=require('node:http')
http.createServer((q,s)=>{
if(/^\/css\/(site|nclean)\.css$/.test(q.url)){s.setHeader('content-type','text/css');return require('fs').createReadStream(process.env.TEST_CSS+q.url.slice(4)).pipe(s)}
const req=http.request({hostname:'127.0.0.1',port:q.url.startsWith('/crm/')?19002:19003,path:q.url,method:q.method,headers:q.headers},res=>{
s.writeHead(res.statusCode,res.headers);res.pipe(s)})
req.on('error',()=>{s.writeHead(502);s.end()});q.pipe(req)
}).listen(19004,'127.0.0.1')
