#!/usr/bin/env bash
set -euo pipefail

# Prepend standard macOS Homebrew / MySQL binary locations for non-login GUI shells (e.g. IntelliJ IDEA).
export PATH="/opt/homebrew/bin:/opt/homebrew/opt/mysql/bin:/usr/local/bin:/usr/local/opt/mysql/bin:${PATH:-/usr/bin:/bin:/usr/sbin:/sbin}"

MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_START_TIMEOUT="${MYSQL_START_TIMEOUT:-20}"

is_mysql_listening() {
  if command -v nc >/dev/null 2>&1; then
    nc -z "$MYSQL_HOST" "$MYSQL_PORT" >/dev/null 2>&1
    return $?
  fi
  (exec 3<>"/dev/tcp/${MYSQL_HOST}/${MYSQL_PORT}") >/dev/null 2>&1
}

# Fast check: If MySQL is already listening, exit immediately with zero delay.
if is_mysql_listening; then
  echo "✔ MySQL is already running on ${MYSQL_HOST}:${MYSQL_PORT}."
  exit 0
fi

# Avoid spawning a duplicate mysqld (which fails with ibdata1 lock error 35) if one is already alive.
if command -v pgrep >/dev/null 2>&1 && pgrep -u "$(id -u)" -x mysqld >/dev/null 2>&1; then
  echo "⏳ A local mysqld process is already running; waiting for ${MYSQL_HOST}:${MYSQL_PORT}..."
else
  echo "⚡ MySQL is not running on ${MYSQL_HOST}:${MYSQL_PORT}. Attempting to start MySQL..."

  # Attempt starting through brew services first, then mysql.server, then docker compose.
  if command -v brew >/dev/null 2>&1 && brew list --formula mysql >/dev/null 2>&1; then
    echo "Starting MySQL via 'brew services start mysql'..."
    brew services start mysql
  elif command -v mysql.server >/dev/null 2>&1; then
    echo "Starting MySQL via 'mysql.server start'..."
    mysql.server start
  elif [[ -f "docker-compose.yml" ]] && command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
    echo "Starting MySQL via 'docker compose up -d mysql'..."
    docker compose up -d mysql
  else
    echo "❌ Error: Could not start MySQL via Homebrew ('brew services'), 'mysql.server', or 'docker compose'." >&2
    exit 1
  fi
fi

echo "Waiting for MySQL to accept connections on ${MYSQL_HOST}:${MYSQL_PORT}..."
counter=0
while ! is_mysql_listening; do
  sleep 1
  counter=$((counter + 1))
  if (( counter >= MYSQL_START_TIMEOUT )); then
    echo "❌ Error: MySQL failed to start within ${MYSQL_START_TIMEOUT} seconds." >&2
    exit 1
  fi
done

echo "✔ MySQL is now running and accepting connections on ${MYSQL_HOST}:${MYSQL_PORT}."
exit 0
