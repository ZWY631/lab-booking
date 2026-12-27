#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CRED="${LAB_DB_CREDENTIALS_FILE:-/workspace/lab-booking/.db-credentials}"
if [[ ! -f "$CRED" ]]; then
  echo "找不到数据库凭据文件: $CRED" >&2
  exit 1
fi
while IFS='=' read -r key value || [[ -n "${key:-}" ]]; do
  [[ -z "${key}" || "${key}" =~ ^[[:space:]]*# ]] && continue
  key="$(echo "$key" | tr -d '[:space:]')"
  value="${value%$''}"
  case "$key" in
    host) export LAB_DB_HOST="$value" ;;
    port) export LAB_DB_PORT="$value" ;;
    database) export LAB_DB_NAME="$value" ;;
    username) export LAB_DB_USER="$value" ;;
    password) export LAB_DB_PASSWORD="$value" ;;
  esac
done < "$CRED"
export JAVA_HOME="${JAVA_HOME:-/opt/jdk-17}"
export PATH="$JAVA_HOME/bin:$PATH"
cd "$ROOT"
exec mvn -q spring-boot:run -Dspring-boot.run.jvmArguments="-Duser.timezone=Asia/Shanghai"
