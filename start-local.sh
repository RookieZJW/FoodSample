#!/usr/bin/env bash
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"
echo "==> 检查本地 MySQL（127.0.0.1:3306）..."
if ! (echo > /dev/tcp/127.0.0.1/3306) 2>/dev/null; then
  echo "!! 未检测到本地 MySQL（127.0.0.1:3306）。请先启动 MySQL，并按 docs/部署文档.md 创建 food_sample 数据库与账号。" >&2
  exit 1
fi
echo "==> 启动后端（local 模式：本地 MySQL + 本地文件存储 + 内置温湿度模拟上报）"
(cd "$ROOT/backend" && mvn -q package -DskipTests && java -jar target/food-sample-management-1.0.0.jar --spring.profiles.active=local) &
BACKEND_PID=$!
echo "==> 等待后端就绪..."
for i in $(seq 1 60); do
  if curl -s http://127.0.0.1:8080/api/health >/dev/null 2>&1; then break; fi
  sleep 1
done
echo "==> 启动前端开发服务器 http://127.0.0.1:5180"
(cd "$ROOT/frontend" && npm install && npm run dev) &
FRONTEND_PID=$!
trap 'kill $BACKEND_PID $FRONTEND_PID 2>/dev/null || true' INT TERM EXIT
wait
