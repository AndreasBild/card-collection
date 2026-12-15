#!/usr/bin/env bash
set -euo pipefail

# Prepend standard macOS Homebrew / MySQL binary locations for non-login GUI shells (e.g. IntelliJ IDEA).
export PATH="/opt/homebrew/bin:/opt/homebrew/opt/mysql/bin:/usr/local/bin:/usr/local/opt/mysql/bin:${PATH:-/usr/bin:/bin:/usr/sbin:/sbin}"

MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_STOP_TIMEOUT="${MYSQL_STOP_TIMEOUT:-20}"

is_mysql_listening() {
  if command -v nc >/dev/null 2>&1; then
    nc -z "$MYSQL_HOST" "$MYSQL_PORT" >/dev/null 2>&1
    return $?
  fi
  (exec 3<>"/dev/tcp/${MYSQL_HOST}/${MYSQL_PORT}") >/dev/null 2>&1
}

is_docker_mysql_running() {
  [[ -f "docker-compose.yml" ]] || return 1
  command -v docker >/dev/null 2>&1 || return 1
  docker info >/dev/null 2>&1 || return 1
  docker compose ps --status running --services 2>/dev/null | grep -qx "mysql"
}

is_brew_mysql_service_active() {
  command -v brew >/dev/null 2>&1 || return 1
  brew list --formula mysql >/dev/null 2>&1 || return 1
  local status
  status="$(brew services list 2>/dev/null | awk '$1 == "mysql" {print $2; exit}' || true)"
  [[ -n "$status" && "$status" != "none" && "$status" != "stopped" ]]
}

# Fast check: If MySQL is already stopped, exit immediately with zero delay.
if ! is_mysql_listening; then
  echo "✔ MySQL is already stopped on ${MYSQL_HOST}:${MYSQL_PORT}."
  exit 0
fi

echo "⚡ MySQL is running on ${MYSQL_HOST}:${MYSQL_PORT}. Shutting down gracefully..."

# Stop via whichever supervisor owns the running instance (Docker -> brew services -> mysql.server).
if is_docker_mysql_running; then
  echo "Stopping MySQL via 'docker compose stop mysql'..."
  docker compose stop mysql
elif is_brew_mysql_service_active; then
  echo "Stopping MySQL via 'brew services stop mysql'..."
  brew services stop mysql
elif command -v mysql.server >/dev/null 2>&1; then
  echo "Stopping MySQL via 'mysql.server stop'..."
  mysql.server stop
else
  echo "❌ Error: MySQL is listening on ${MYSQL_HOST}:${MYSQL_PORT}, but could not find 'docker compose', active 'brew services', or 'mysql.server' to stop it gracefully." >&2
  exit 1
fi

echo "Waiting for MySQL on ${MYSQL_HOST}:${MYSQL_PORT} to stop accepting connections..."
counter=0
while is_mysql_listening; do
  sleep 1
  counter=$((counter + 1))
  if (( counter >= MYSQL_STOP_TIMEOUT )); then
    echo "❌ Error: MySQL failed to stop within ${MYSQL_STOP_TIMEOUT} seconds." >&2
    exit 1
  fi
done

echo "✔ MySQL has shut down gracefully on ${MYSQL_HOST}:${MYSQL_PORT}."
exit 0
