#!/usr/bin/env bash
# Runs the real application (production application.yml) against PostgreSQL:
#  1. startup applies the Flyway migrations and Hibernate validates every entity against them;
#  2. eight customers book the same slot at once and exactly one booking may succeed.
# Expects PostgreSQL on localhost:5432 with database/user/password "slotops" (see the CI service).
set -euo pipefail

cd "$(dirname "$0")/../../slotops-api"

export JWT_SECRET="$(openssl rand -base64 48)"
export PGPASSWORD=slotops
PSQL=(psql -h localhost -U slotops -d slotops -v ON_ERROR_STOP=1 -q)

./gradlew bootJar --no-daemon -q
JAR=$(ls build/libs/*.jar | grep -v -- '-plain' | head -1)
java -jar "$JAR" > app.log 2>&1 &
APP_PID=$!
trap 'kill "$APP_PID" 2>/dev/null || true' EXIT

for _ in $(seq 1 60); do
  if curl -sf http://localhost:8080/v3/api-docs > /dev/null; then break; fi
  if ! kill -0 "$APP_PID" 2>/dev/null; then echo "Application exited during startup:"; cat app.log; exit 1; fi
  sleep 2
done
if ! curl -sf http://localhost:8080/v3/api-docs > /dev/null; then
  echo "Application did not start within 120s:"; cat app.log; exit 1
fi
echo "Application started; applied migrations:"
"${PSQL[@]}" -c "select version, description, success from flyway_schema_history order by installed_rank"

# A bookable slot two days ahead (Seoul time), with an open rule for that weekday.
DATE=$(TZ=Asia/Seoul date -d '+2 days' +%F)
DOW=$(TZ=Asia/Seoul date -d '+2 days' +%u)
"${PSQL[@]}" <<SQL
insert into organizations (id, name, slug, status) values (1, 'Smoke Org', 'smoke-org', 'ACTIVE');
insert into locations (id, organization_id, name, timezone, status) values (1, 1, 'Smoke Studio', 'Asia/Seoul', 'ACTIVE');
insert into resources (id, organization_id, location_id, resource_type, name, capacity, slot_unit_minutes,
                       min_booking_minutes, max_booking_minutes, buffer_minutes, base_price, currency, status)
values (1, 1, 1, 'ROOM', 'Smoke Room', 4, 60, 60, 180, 0, 10000, 'KRW', 'ACTIVE');
insert into availability_rules (resource_id, day_of_week, start_time, end_time, is_open, lead_time_minutes)
values (1, $DOW, '09:00', '18:00', true, 0);
SQL

echo "Seeded a bookable resource; sending concurrent bookings for $DATE 10:00"
REQUESTS=8
CODES_DIR=$(mktemp -d)
CURL_PIDS=()
for i in $(seq 1 "$REQUESTS"); do
  curl -s --max-time 60 -o /dev/null -w '%{http_code}' -X POST http://localhost:8080/api/v1/public/reservations \
    -H 'Content-Type: application/json' \
    -d "{\"resourceId\":1,\"date\":\"$DATE\",\"startTime\":\"10:00\",\"durationMinutes\":60,\"guestCount\":2,
         \"customer\":{\"name\":\"Customer $i\",\"email\":null,\"phone\":\"010-0000-000$i\"}}" \
    > "$CODES_DIR/$i" &
  CURL_PIDS+=("$!")
done
# Wait for the requests only; a bare `wait` would also wait for the application process.
wait "${CURL_PIDS[@]}" || true

CODES=$(for f in "$CODES_DIR"/*; do printf '%s ' "$(cat "$f")"; done)
BOOKED=$("${PSQL[@]}" -tA -c "select count(*) from reservations where resource_id = 1")
echo "Concurrent booking status codes: $CODES"
echo "Reservations stored: $BOOKED"

# One status code per file, without a trailing newline: count matching files.
CREATED=$(grep -lx 201 "$CODES_DIR"/* | wc -l)
CONFLICTS=$(grep -lx 409 "$CODES_DIR"/* | wc -l)
if [ "$CREATED" -ne 1 ] || [ "$CONFLICTS" -ne $((REQUESTS - 1)) ] || [ "$BOOKED" -ne 1 ]; then
  echo "Expected exactly one 201, $((REQUESTS - 1)) x 409 and one stored reservation."
  cat app.log
  exit 1
fi
echo "PostgreSQL smoke test passed."
