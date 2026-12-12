// 빌드된 프론트엔드(dist)를 서빙하고 /api 요청은 백엔드로 넘기는 정적 서버 (외부 패키지 없음).
// 개발 서버(vite)의 /api 프록시와 같은 경로 구조를 배포 환경에서도 유지한다.
//
// 사용: node serve-frontend.mjs --dist <dist 폴더> --port 4173 --api http://localhost:8090
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const args = Object.fromEntries(
  process.argv.slice(2).reduce((acc, cur, i, arr) => {
    if (cur.startsWith('--')) acc.push([cur.slice(2), arr[i + 1]]);
    return acc;
  }, []),
);
const DIST = path.resolve(args.dist ?? 'dist');
const PORT = Number(args.port ?? 4173);
const API = new URL(args.api ?? 'http://localhost:8090');

const TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.txt': 'text/plain; charset=utf-8',
};

function proxy(req, res) {
  const upstream = http.request(
    {
      hostname: API.hostname,
      port: API.port,
      path: req.url,
      method: req.method,
      headers: { ...req.headers, host: `${API.hostname}:${API.port}` },
    },
    (up) => {
      res.writeHead(up.statusCode ?? 502, up.headers);
      up.pipe(res);
    },
  );
  upstream.on('error', (err) => {
    res.writeHead(502, { 'content-type': 'text/plain; charset=utf-8' });
    res.end(`backend unavailable: ${err.message}`);
  });
  req.pipe(upstream);
}

function serveStatic(req, res) {
  const urlPath = decodeURIComponent(new URL(req.url, 'http://x').pathname);
  let file = path.join(DIST, urlPath);
  // dist 밖으로 나가는 경로는 막는다
  if (!file.startsWith(DIST)) {
    res.writeHead(403).end();
    return;
  }
  if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) {
    // SPA: 파일이 없는 경로는 index.html (React Router 가 처리)
    file = path.join(DIST, 'index.html');
  }
  const type = TYPES[path.extname(file).toLowerCase()] ?? 'application/octet-stream';
  const headers = { 'content-type': type };
  // 해시가 붙은 빌드 파일은 오래 캐시, index.html 은 매번 새로
  headers['cache-control'] = file.includes(`${path.sep}assets${path.sep}`) ? 'public, max-age=31536000, immutable' : 'no-cache';
  res.writeHead(200, headers);
  fs.createReadStream(file).pipe(res);
}

http
  .createServer((req, res) => {
    if (req.url.startsWith('/api/')) proxy(req, res);
    else serveStatic(req, res);
  })
  .listen(PORT, () => {
    console.log(`SPORTIVE frontend: http://localhost:${PORT}  (dist=${DIST}, api=${API.origin})`);
  });
