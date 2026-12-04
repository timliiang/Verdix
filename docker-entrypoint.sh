#!/bin/sh
# Container start-up for the Verdix image (see Dockerfile).
set -e

# Render (and most hosts) hand over the database as one URL:
#     postgresql://user:password@host:port/database
# JDBC wants the same thing without the credentials and with a "jdbc:" prefix:
#     jdbc:postgresql://host:port/database
# Keep everything after the last "@", and pass the user and password separately (POSTGRES_USER,
# POSTGRES_PASSWORD). Spring reads SPRING_DATASOURCE_URL as spring.datasource.url, overriding the
# DB_HOST/DB_PORT version in application.properties. Without DATABASE_URL (e.g. docker compose),
# that DB_HOST/DB_PORT version applies unchanged.
if [ -n "$DATABASE_URL" ]; then
    export SPRING_DATASOURCE_URL="jdbc:postgresql://${DATABASE_URL##*@}"
fi

# exec replaces this shell with Java, so Java becomes PID 1 and receives the platform's stop signal
# (SIGTERM) directly and can shut down cleanly. JAVA_OPTS is left unquoted to split into flags.
exec java $JAVA_OPTS -jar app.jar
